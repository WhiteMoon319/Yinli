package io.github.whitemoon319.yinli

import android.content.Context
import android.os.Bundle
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Private storage for extension scripts and their metadata.
 *
 * The settings app owns imports and metadata. QQ Music keeps a private mirror
 * of the scripts named by the synced options, pulled through the existing
 * signature-checked settings provider. No script text is stored in options.
 */
internal object ExtStore {
    private val lock = Any()

    private fun root(ctx: Context): File = File(ctx.filesDir, "yinli/ext")

    fun isHost(ctx: Context): Boolean = ctx.packageName == QQ

    /** Ordered metadata from an options snapshot (host) or local preferences (app). */
    fun sources(ctx: Context, config: JSONObject? = null): List<ExtSource> =
        extSourcesFrom(config ?: if (isHost(ctx)) Yinli.config else ctx.options())

    fun file(ctx: Context, source: ExtSource): File {
        require(validExtId(source.id) && source.fileName == "${source.id}.js")
        return File(root(ctx), source.fileName)
    }

    fun read(ctx: Context, source: ExtSource): String? = runCatching {
        val f = file(ctx, source)
        if (!f.isFile || f.length() !in 1..ExtKeys.MAX_SCRIPT_BYTES.toLong()) return null
        f.readText()
    }.getOrNull()

    private fun write(ctx: Context, source: ExtSource, script: String) {
        val dir = root(ctx)
        check(dir.isDirectory || dir.mkdirs()) { "无法创建音源目录" }
        val target = file(ctx, source)
        val temp = File.createTempFile("src-", ".part", dir)
        try {
            temp.writeText(script)
            if (!temp.renameTo(target)) {
                target.delete()
                check(temp.renameTo(target)) { "无法保存音源脚本" }
            }
        } finally {
            temp.delete()
        }
    }

    /** Called in the host process after options changed. Pulls only missing/changed scripts. */
    fun sync(ctx: Context, config: JSONObject): List<ExtSource> = synchronized(lock) {
        val sources = extSourcesFrom(config)
        val dir = root(ctx)
        if (!dir.isDirectory) dir.mkdirs()
        val wanted = sources.map { it.fileName }.toSet()
        for (s in sources) {
            val target = file(ctx, s)
            if (target.isFile && target.length().toInt() == s.size && s.updatedAt > 0 && target.lastModified() / 1000L >= s.updatedAt / 1000L) continue
            val result = runCatching {
                ctx.contentResolver.call(configUri, "extScript", s.id, Bundle())?.getByteArray("script")
            }.getOrNull()
            if (result != null && result.size in 1..ExtKeys.MAX_SCRIPT_BYTES) {
                val text = runCatching { String(result, Charsets.UTF_8) }.getOrNull() ?: continue
                runCatching { write(ctx, s, text).also { target.setLastModified(s.updatedAt) } }
            }
        }
        dir.listFiles()?.filter { it.isFile && it.name.endsWith(".js") && it.name !in wanted }?.forEach { it.delete() }
        sources
    }

    /** App process: pull a script from imported bytes or URL and persist metadata. */
    fun install(
        ctx: Context, kind: ExtKind, meta: ExtMeta, script: String,
        url: String = "", subscription: String = "", allowReplace: Boolean = true,
    ): ExtSource = synchronized(lock) {
        require(script.isNotEmpty() && script.toByteArray().size <= ExtKeys.MAX_SCRIPT_BYTES) { "脚本过大" }
        val id = extSourceId(kind, meta.name, meta.author)
        val previous = sources(ctx).firstOrNull { it.id == id }
        // Subscription additions pass false: an existing local/other-subscription
        // source with the same id stays untouched. Manual imports keep the old
        // replace-by-reimport behavior (the default).
        if (previous != null && !allowReplace) {
            check(false) { "音源 ID 已被「${previous.name.take(40)}」占用，未覆盖" }
        }
        val now = System.currentTimeMillis()
        val source = ExtSource(
            id = id, name = meta.name.trim().take(80), kind = kind,
            version = meta.version.trim().take(40), author = meta.author.trim().take(80),
            description = meta.description.trim().take(400), homepage = meta.homepage.trim().take(300),
            enabled = previous?.enabled ?: true, fileName = "$id.js", size = script.toByteArray().size,
            updatedAt = now, installedAt = previous?.installedAt ?: now,
            platforms = meta.platforms.distinct().take(12), qualities = meta.qualities.distinct().take(12),
            actions = meta.actions.distinct().take(12), userVariables = meta.userVariables.take(8192), error = "",
            url = safeUrl(url).ifBlank { previous?.url.orEmpty() },
            subscription = safeUrl(subscription).ifBlank { previous?.subscription.orEmpty() },
            checkedAt = previous?.checkedAt ?: 0L,
        )
        write(ctx, source, script)
        val list = sources(ctx).toMutableList()
        val index = list.indexOfFirst { it.id == id }
        if (index >= 0) list[index] = source else {
            check(list.size < ExtKeys.MAX_SOURCES) { "最多添加 ${ExtKeys.MAX_SOURCES} 个音源" }
            list.add(source)
        }
        save(ctx, list)
        source
    }

    /**
     * App process: replace an existing source in place, keeping its id, file name,
     * enabled flag, position and update URLs. Used by manual/automatic updates so
     * queue tickets and the user's priority order survive a script refresh.
     */
    fun update(ctx: Context, id: String, kind: ExtKind, meta: ExtMeta, script: String): ExtSource? = synchronized(lock) {
        require(script.isNotEmpty() && script.toByteArray().size <= ExtKeys.MAX_SCRIPT_BYTES) { "脚本过大" }
        val list = sources(ctx).toMutableList()
        val index = list.indexOfFirst { it.id == id }
        if (index < 0) return null
        val previous = list[index]
        val now = System.currentTimeMillis()
        val source = previous.copy(
            name = meta.name.trim().take(80).ifBlank { previous.name },
            version = meta.version.trim().take(40), author = meta.author.trim().take(80),
            description = meta.description.trim().take(400), homepage = meta.homepage.trim().take(300),
            size = script.toByteArray().size, updatedAt = now,
            platforms = meta.platforms.distinct().take(12), qualities = meta.qualities.distinct().take(12),
            actions = meta.actions.distinct().take(12), userVariables = meta.userVariables.take(8192),
            checkedAt = now, error = "",
        )
        // A type change would keep the old file name based on the old id; ids are
        // derived from kind+name+author, so an update must keep the same kind.
        if (kind != previous.kind) return null
        write(ctx, source, script)
        list[index] = source
        save(ctx, list)
        source
    }

    /** Marks the result of an update check without touching the script. */
    fun touch(ctx: Context, id: String, at: Long, error: String = "") = synchronized(lock) {
        val list = sources(ctx)
        if (list.none { it.id == id }) return
        // checkedAt/error do not change the script or its capabilities; avoid
        // invalidating adapters and waking QQ Music once per checked source.
        save(ctx, list.map { if (it.id == id) it.copy(checkedAt = at, error = error.take(160)) else it }, bumpRev = false)
    }

    fun remove(ctx: Context, id: String) = synchronized(lock) {
        val list = sources(ctx).filterNot { it.id == id }
        sources(ctx).firstOrNull { it.id == id }?.let { runCatching { file(ctx, it).delete() } }
        save(ctx, list)
    }

    fun setEnabled(ctx: Context, id: String, enabled: Boolean) = synchronized(lock) {
        save(ctx, sources(ctx).map { if (it.id == id) it.copy(enabled = enabled) else it })
    }

    fun markError(ctx: Context, id: String, error: String) = synchronized(lock) {
        val list = sources(ctx)
        if (list.none { it.id == id && it.error != error.take(160) }) return
        save(ctx, list.map { if (it.id == id) it.copy(error = error.take(160)) else it }, bumpRev = false)
    }

    fun reorder(ctx: Context, ids: List<String>) = synchronized(lock) {
        val list = sources(ctx)
        val byId = list.associateBy { it.id }
        val ordered = ids.mapNotNull { byId[it] }.distinctBy { it.id }
        save(ctx, ordered + list.filter { it.id !in ordered.map { s -> s.id } })
    }

    /** Only used by the app (settings provider). Keeps options under the shared size limit. */
    private fun save(ctx: Context, list: List<ExtSource>, bumpRev: Boolean = true) {
        val options = ctx.options()
        val array = JSONArray()
        list.take(ExtKeys.MAX_SOURCES).forEach { array.put(it.toJson()) }
        options.put(ExtKeys.SOURCES, array)
        if (bumpRev) options.put(ExtKeys.REV, options.optLong(ExtKeys.REV) + 1)
        check(options.toString().toByteArray().size <= 250000) { "配置过大" }
        ctx.commitOptions(options)
    }

    /** In-app test/log helper: parse the metadata block out of an LX header without running it. */
    fun lxHeaderMeta(script: String): ExtMeta? {
        val header = Regex("/\\*[\\s\\S]{0,4000}?\\*/").find(script.take(6000))?.value ?: return null
        fun field(name: String) = Regex("@$name\\s+([^\\r\\n*]+)").find(header)?.groupValues?.get(1)?.trim().orEmpty()
        val name = field("name").ifBlank { return null }
        return ExtMeta(name = name, version = field("version"), author = field("author"),
            description = field("description"), homepage = field("homepage"))
    }
}

/** Provider payload used by QQ Music to fetch one script. */
internal fun extScriptPayload(ctx: Context, id: String?): Bundle {
    val reply = Bundle()
    if (id == null || !validExtId(id)) return reply
    val source = ExtStore.sources(ctx).firstOrNull { it.id == id } ?: return reply
    val bytes = runCatching { ExtStore.file(ctx, source).takeIf { it.isFile && it.length() <= ExtKeys.MAX_SCRIPT_BYTES.toLong() }?.readBytes() }.getOrNull()
    if (bytes != null && bytes.isNotEmpty()) reply.putByteArray("script", bytes)
    return reply
}
