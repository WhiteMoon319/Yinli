package io.github.whitemoon319.yinli

import android.content.Context
import org.json.JSONObject

/** Playback, current-song checks and QQ queue identities always keep the local key. */
internal object RecordingBindings {
    val fields = listOf("manual", "cover", "title", "artist", "album", "shift")
    fun portable(id: Long): String {
        require(id > 0)
        return keyFor("netease:$id")
    }
    fun has(data: JSONObject, key: String) = fields.any { data.has("$it.$key") }
    fun resolve(options: JSONObject, local: String, portable: String?): String =
        if (validKey.matches(local) && portable != null && validKey.matches(portable) && !has(options, local)) portable else local

    // Only an explicit choice on the current song can move a legacy binding. Keep files
    // under the old key until the preference commit succeeds, even on an I/O failure.
    fun migrate(ctx: Context, local: String, target: String, replace: Boolean): JSONObject {
        require(local != target && validKey.matches(local) && validKey.matches(target))
        val current = ctx.options()
        require(has(current, local))
        val next = json(current.toString())
        val files = mutableMapOf<String, ByteArray>()
        for (field in fields) {
            val from = "$field.$local"
            val to = "$field.$target"
            if (!current.has(from)) continue
            if (replace || !current.has(to)) {
                if (field == "manual" || field == "cover") {
                    val source = ctx.record(field, local)
                    require(source.length() in 1L..8500000L)
                    files[field] = source.readBytes()
                    next.put(to, maxOf(System.currentTimeMillis(), current.optLong(to) + 1))
                } else next.put(to, current.get(from))
            }
            next.remove(from)
        }
        val live = json(ctx.prefs().getString("song", null))
        check(live.txt("key") == local && live.txt("portable") == target && ctx.options().toString() == current.toString()) {
            "歌曲或设置已变化，请重新选择"
        }
        val originals = mutableMapOf<String, ByteArray?>()
        try {
            for ((kind, bytes) in files) {
                val file = ctx.record(kind, target)
                originals[kind] = file.takeIf { it.isFile }?.readBytes()
                file.store(bytes)
            }
            val latest = json(ctx.prefs().getString("song", null))
            check(latest.txt("key") == local && latest.txt("portable") == target && ctx.options().toString() == current.toString()) {
                "歌曲或设置已变化，请重试"
            }
            ctx.commitOptions(next)
        } catch (error: Throwable) {
            for ((kind, bytes) in originals) {
                val file = ctx.record(kind, target)
                if (bytes == null) file.delete() else file.store(bytes)
            }
            throw error
        }
        return next
    }
}

internal fun JSONObject.bindingKey(options: JSONObject) =
    RecordingBindings.resolve(options, txt("key"), txt("portable"))
