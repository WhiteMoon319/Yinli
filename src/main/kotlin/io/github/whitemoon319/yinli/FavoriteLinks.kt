package io.github.whitemoon319.yinli

import android.content.Context
import android.os.FileObserver
import android.util.AtomicFile
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** QQ keeps separate SongInfo copies in its list and playback service. Keep the
 * native ID, ordering, and saved path intact. Only redirect a missing reference
 * to a recording that was already resolved and validated on this device. */
internal object FavoriteLinks {
    private const val INDEX = "yinli-favorite-links.json"
    private const val LIMIT = 1000
    private val worker = Executors.newSingleThreadExecutor { Thread(it, "YinliFavorites").apply { isDaemon = true } }
    private val pending = AtomicBoolean()
    private val lock = Any()
    private var observer: FileObserver? = null
    @Volatile private var routes = emptyMap<String, File>()
    @Volatile private var root: File? = null
    private val names = android.util.LruCache<String, String>(512)
    @Volatile private var revision = 0L
    private val resolving = ThreadLocal<Boolean>()

    fun start(ctx: Context, primary: Boolean) {
        val folder = ctx.noBackupFilesDir
        root = File(ctx.cacheDir, "yinli-library").canonicalFile
        if (!primary) synchronized(lock) {
            if (Yinli.stopped) return
            observer?.stopWatching()
            observer = object : FileObserver(folder, FileObserver.MOVED_TO or FileObserver.DELETE or FileObserver.CLOSE_WRITE) {
                override fun onEvent(event: Int, path: String?) {
                    if (path == INDEX) reload(ctx)
                }
            }.also { it.startWatching() }
        }
        // Upgrade the previous build's explicit choices only when this device already
        // has a locally verified marker. Never search or fetch audio in the background.
        if (primary && CloudStream.enabled()) {
            val before = revision
            val choices = ctx.getSharedPreferences(SyncedFavorite.STORE, Context.MODE_PRIVATE).all.filterKeys { validKey.matches(it) }
            if (choices.isNotEmpty() && ServiceProbe.supported(ctx)) {
                val old = synchronized(lock) { read(ctx) }
                val legacy = mutableSetOf<String>()
                for ((key, value) in choices.entries.take(LIMIT)) {
                    if (Yinli.stopped || !CloudStream.enabled()) break
                    if (!validKey.matches(key) || value !is String || old.has(key)) continue
                    val entry = CloudTransfer.parse(value) ?: continue
                    val file = runCatching { CloudSession.existingFavorite(ctx, entry) }.getOrNull() ?: continue
                    old.put(key, file.name)
                    legacy.add(key)
                }
                if (legacy.isNotEmpty()) synchronized(lock) {
                    if (before != revision || Yinli.stopped) return@synchronized
                    val fresh = read(ctx)
                    for (key in legacy) if (!fresh.has(key) && fresh.length() < LIMIT) fresh.put(key, old.txt(key))
                    File(folder, INDEX).store(fresh.toString().toByteArray())
                }
            }
        }
        reload(ctx)
    }
    fun close() {
        synchronized(lock) { observer?.stopWatching(); observer = null; routes = emptyMap() }
        worker.shutdownNow()
    }
    fun clear(ctx: Context) = synchronized(lock) {
        revision++
        routes = emptyMap()
        AtomicFile(File(ctx.noBackupFilesDir, INDEX)).delete()
    }
    private fun read(ctx: Context): JSONObject {
        val index = File(ctx.noBackupFilesDir, INDEX)
        if (!index.isFile || index.length() !in 1..256000L) return JSONObject()
        return json(index.readText())
    }
    private fun reload(ctx: Context) {
        if (Yinli.stopped || !pending.compareAndSet(false, true)) return
        runCatching { worker.execute {
            pending.set(false)
            if (Yinli.stopped) return@execute
            runCatching {
                val data = synchronized(lock) { read(ctx) }
                val dir = root ?: return@execute
                val ready = LinkedHashMap<String, File>()
                if (data.length() in 1..LIMIT && ServiceProbe.supported(ctx)) {
                    for (key in data.keys()) {
                        if (Yinli.stopped) return@execute
                        val name = data.txt(key)
                        if (!validKey.matches(key) || !FavoriteRecording.accepts(name)) continue
                        val file = File(dir, name)
                        if (file.length() != CloudSession.TICKET_SIZE.toLong() || file.canonicalFile != file) continue
                        // Includes the active account check. No network work during list binding.
                        if (runCatching { CloudSession.streamInfo(ctx, file) }.isSuccess) ready[key] = file
                    }
                }
                synchronized(lock) {
                    if (!Yinli.stopped && read(ctx).toString() == data.toString()) routes = ready
                }
                if (ready.isNotEmpty()) GlassLog.i("catalog favorite links ready=${ready.size}")
            }.onFailure { GlassLog.w("favorite links load ${it.javaClass.simpleName}") }
        } }
    }

    fun key(hint: FavoriteRecording.Hint, qqId: Long, title: String, artist: String): String? {
        // The same marker survives QQ's local -> synced ID conversion. Pathless entries
        // need an exact QQ cloud ID and credits; never identify a song by title alone.
        val identity = FavoriteRecording.identity(hint, qqId, title, artist) ?: return null
        return names.get(identity) ?: keyFor(identity).also { names.put(identity, it) }
    }

    /** Called on the source worker, only after local entitlement and stream preparation. */
    fun connect(ctx: Context, keys: Set<String>, entry: CloudTransfer, location: String, current: () -> Boolean): Boolean {
        val before = revision
        if (keys.size !in 1..2 || keys.any { !validKey.matches(it) } || !current()) return false
        val file = CloudStream.marker(ctx.cacheDir, location) ?: return false
        if (CloudSession.recording(ctx, location) != entry.id || !current()) return false
        CloudSession.pin(ctx, file, true)
        synchronized(lock) {
            if (before != revision || !current() || !file.isFile) return false
            val index = File(ctx.noBackupFilesDir, INDEX)
            val data = read(ctx)
            for (key in keys) {
                data.remove(key)
                while (data.length() >= LIMIT) data.remove(data.keys().next())
                data.put(key, file.name)
            }
            index.store(data.toString().toByteArray())
            root = file.parentFile
            routes = routes.filterKeys { data.has(it) } + keys.associateWith { file }
        }
        GlassLog.i("catalog favorite linked to local stream")
        return true
    }

    @JvmStatic fun active() = routes.isNotEmpty() && !Yinli.stopped && CloudStream.enabled()

    // Called by SongInfo's path getter in both processes. Never do network, credential,
    // or preferences operations here. Other files and normal online QQ songs pass through.
    @JvmStatic fun path(model: Any, type: Int, raw: String?): String? {
        if (!active() || resolving.get() == true) return null
        val hint = FavoriteRecording.hint(type, raw, false) ?: return null
        resolving.set(true)
        return try {
            val key = if (hint.name != null) key(hint, 0, "", "") else
                key(hint, Songs.id(model), Songs.title(model).orEmpty(), Songs.artist(model).orEmpty())
            val target = routes[key ?: return null] ?: run {
                val legacyKey = FavoriteRecording.choice(Songs.id(model), hint.name, Songs.title(model).orEmpty().trim(),
                    Songs.artist(model).orEmpty().trim(), Songs.album(model).orEmpty().trim(), Songs.duration(model))
                val digest = names.get(legacyKey) ?: keyFor(legacyKey).also { names.put(legacyKey, it) }
                routes[digest] ?: return null
            }
            if (hint.name != null && hint.name != target.name && File(root, hint.name).isFile) return null
            target.path.takeIf { target.length() == CloudSession.TICKET_SIZE.toLong() }
        } finally { resolving.remove() }
    }
}
