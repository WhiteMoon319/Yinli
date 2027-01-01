package io.github.whitemoon319.yinli

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.Toast
import java.util.concurrent.atomic.AtomicLong
import kotlin.concurrent.thread

/** Resolve a missing synced local entry with this device's account. Once a valid stream
 * is linked, let QQ build its regular favorites queue from the same list and position. */
internal object SyncedFavorite {
    private val generation = AtomicLong()
    private val main = Handler(Looper.getMainLooper())
    internal const val STORE = "yinli-favorite-choices"
    fun clear(ctx: Context) {
        generation.incrementAndGet()
        FavoriteLinks.clear(ctx)
        ctx.getSharedPreferences(STORE, Context.MODE_PRIVATE).edit().clear().apply()
    }
    private fun refresh(row: View) {
        var view: View? = row
        while (view != null) {
            val list = view as? android.widget.AbsListView
            if (list != null) {
                list.post { if (list.isAttachedToWindow) list.invalidateViews() }
                return
            }
            view = view.parent as? View
        }
        row.invalidate()
    }
    class Binding(val keys: Set<String>, val resume: (String) -> Boolean)
    @JvmStatic fun nextClick() = generation.incrementAndGet()

    @JvmStatic fun onClick(request: Long, host: Activity, row: View, model: Any, type: Int, path: String?,
                           readPath: java.util.function.Supplier<String?>,
                           sameRow: java.util.function.BooleanSupplier, original: Runnable): Boolean {
        if (!CloudStream.enabled() || Yinli.stopped || Looper.myLooper() != Looper.getMainLooper()) return false
        val ctx = host.applicationContext
        val available = path != null && ExtPaths.isNeStream(path) && CloudStream.marker(ctx.cacheDir, path) != null
        val hint = FavoriteRecording.hint(type, path, available) ?: return false
        val title = Songs.title(model).orEmpty().trim()
        val artist = Songs.artist(model).orEmpty().trim()
        val album = Songs.album(model).orEmpty().trim()
        val ms = Songs.duration(model)
        val qqId = Songs.id(model)
        if (title.isBlank() || artist.isBlank() || title.length > 240 || artist.length > 512 || album.length > 240) return false
        if (hint.name == null && qqId <= 0) return false
        val key = FavoriteLinks.key(hint, qqId, title, artist) ?: return false
        val selection = keyFor(FavoriteRecording.choice(qqId, hint.name, title, artist, album, ms))
        val keys = mutableSetOf(key)
        if (type == 21 && hint.name != null) {
            // The service may receive a copy without the sender's path.
            FavoriteLinks.key(FavoriteRecording.Hint(null, null), qqId, title, artist)?.let { keys.add(it) }
        }
        return Click(request, host, row, title, artist, album, ms, hint, selection, keys, readPath, sameRow, original).start()
    }

    private class Click(
        val request: Long, val host: Activity, val row: View, val title: String, val artist: String,
        val album: String, val ms: Long, val hint: FavoriteRecording.Hint, val selection: String,
        val keys: Set<String>, val readPath: java.util.function.Supplier<String?>,
        val sameRow: java.util.function.BooleanSupplier, val original: Runnable,
    ) {
        private val ctx = host.applicationContext
        private val choices by lazy { ctx.getSharedPreferences(STORE, Context.MODE_PRIVATE) }
        private fun current() = generation.get() == request && !Yinli.stopped && CloudStream.enabled() &&
            !host.isFinishing && !host.isDestroyed && row.isAttachedToWindow
        private fun visible() = current() && row.isShown && runCatching { sameRow.asBoolean }.getOrDefault(false)
        private fun toast(text: String) = Toast.makeText(host, text, Toast.LENGTH_LONG).show()
        private fun later(action: () -> Unit) {
            main.post {
                if (visible()) runCatching(action).onFailure { toast("无法打开这条收藏，请重试") }
            }
        }
        private fun work(action: () -> Unit) {
            thread(name = "YinliFavorite", isDaemon = true) {
                if (current()) runCatching(action).onFailure { later { toast("无法核对网易云版本，请稍后再试") } }
            }
        }
        private fun matches(song: CatalogSong) = FavoriteRecording.matches(title, artist, album, ms,
            song.title, song.artists, song.album, song.ms)

        fun start(): Boolean {
            if (!visible()) return false
            GlassLog.i("catalog favorite missing local copy, reference=${hint.recording != null} path=${hint.name != null}")
            work {
                if (!ServiceProbe.supported(ctx)) { later { original.run() }; return@work }
                val saved = CloudTransfer.parse(choices.getString("v2:$selection", null) ?: choices.getString(selection, null).orEmpty())
                val entry = saved ?: hint.recording
                if (entry == null) { later { ask() }; return@work }
                val metadata = CatalogSearch.lookup(entry)
                later {
                    if (metadata == null || (saved == null && !matches(metadata))) ask()
                    else play(metadata, entry)
                }
            }
            return true
        }

        private fun ask() {
            PlayerSheet(host, "本机缺少这条收藏的文件 · $title", listOf(
                "用歌名和歌手在网易云查找版本", "交给 QQ 音乐处理",
            )) { option ->
                if (option == 1) later { original.run() }
                else if (visible()) search()
            }.show()
        }
        private fun search() = work {
            val hits = CatalogSearch.fetch("$title $artist".take(150), 0)
                .filter { it.ms in 1..86_400_000L && it.artists.isNotEmpty() }
                .distinctBy { it.id }.sortedByDescending { matches(it) }
            later {
                if (hits.isEmpty()) { toast("未找到可核对的版本，请在单曲搜索中选择"); return@later }
                PlayerSheet(host, "选择网易云版本 · 成功关联后本机记住", hits.map {
                    "${it.title} · ${it.artists.joinToString(" / ")}\n${it.album} · ${clock(it.ms)} · ${it.id}"
                }) { index ->
                    val chosen = hits[index]
                    val entry = CloudTransfer(chosen.id.toLong(), chosen.ms)
                    if (visible()) later { play(chosen, entry) }
                }.show()
            }
        }
        private fun play(song: CatalogSong, entry: CloudTransfer, attempt: Int = 0) {
            if (!visible()) return
            if (!host.hasWindowFocus()) {
                if (attempt < 20) main.postDelayed({ play(song, entry, attempt + 1) }, 75)
                else toast("播放页未获得焦点，请重新点按")
                return
            }
            GlassLog.i("catalog favorite device-local playback")
            val binding = Binding(keys) { location ->
                if (!visible()) true // The list changed. Do not submit a different song.
                else {
                    choices.edit().remove(selection).putString("v2:$selection", entry.code).apply()
                    if (readPath.get() != location) false
                    else {
                        original.run()
                        refresh(row)
                        GlassLog.i("catalog favorite resumed native list")
                        true
                    }
                }
            }
            CatalogPlayer.open(host, song, ::current, transfer = entry, favorite = binding)
        }
    }
}
