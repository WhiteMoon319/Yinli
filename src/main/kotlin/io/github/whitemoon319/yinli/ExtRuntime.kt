package io.github.whitemoon319.yinli

import android.content.Context
import com.whl.quickjs.android.QuickJSLoader
import com.whl.quickjs.wrapper.JSCallFunction
import com.whl.quickjs.wrapper.QuickJSContext
import okhttp3.Call
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.URLDecoder
import java.net.UnknownHostException
import java.net.UnknownServiceException
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.interfaces.RSAPublicKey
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.ThreadFactory
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.locks.ReentrantLock
import java.util.zip.ZipFile
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import javax.net.ssl.SSLException
import kotlin.concurrent.withLock

/**
 * QuickJS host for extension music sources (LX Music and MusicFree scripts).
 *
 * One [ExtSession] owns one dedicated daemon thread and one QuickJSContext. All
 * access to the context happens on that worker thread; public adapter calls
 * block on a latch and are serialized per adapter. Assets and crypto/HTTP
 * bridges live here as well so callers only deal with ExtAdapter.
 *
 * The native bridge names (and the JS side in assets/ext/runtime.js) are:
 *   __yinli_entry(kind, reqId, payloadJson)  Kotlin -> JS
 *   __yinli_http(reqId, specJson)            JS -> Kotlin (async result via __yinliHttpDone)
 *   __yinli_timer / __yinli_clearTimer       JS -> Kotlin (via __yinliTimerDone)
 *   __yinli_crypto(specJson)                 JS -> Kotlin (synchronous)
 *   __yinli_log(level, tag, message)         JS -> Kotlin (rate limited)
 *   __yinli_complete(reqId, ok, payloadJson) JS -> Kotlin (releases the latch)
 */
internal object ExtRuntime {
    // Some LX sources perform a network handshake during initialization.
    // Allow more than the old 4s so slow-but-valid sources are not dropped;
    // the JS harness timer fires slightly earlier with a readable message.
    private const val INIT_TIMEOUT_MS = 8000L
    private const val MAX_ERROR_CHARS = 160

    private val sessions = ConcurrentHashMap<String, ExtSession>()

    @Volatile
    private var quickJsReady = false

    private fun ensureQuickJs() {
        if (quickJsReady) return
        synchronized(this) {
            if (quickJsReady) return
            QuickJSLoader.init()
            quickJsReady = true
        }
    }

    /** Static inspection in a throwaway sandbox. Never throws for bad scripts. */
    fun inspect(script: String, kind: ExtKind? = null): ExtInspect {
        if (script.isBlank()) return ExtInspect(kind, null, "脚本为空")
        if (utf8Size(script) > ExtKeys.MAX_SCRIPT_BYTES) return ExtInspect(kind, null, "脚本过大（上限 1 MiB）")
        try {
            ensureQuickJs()
        } catch (t: Throwable) {
            return ExtInspect(kind, null, "QuickJS 运行时不可用")
        }
        val started = System.currentTimeMillis()
        val session = ExtSession(
            name = "inspect",
            ctx = null,
            script = script,
            requestedKind = kind?.id ?: "auto",
            sourceName = "",
            userVariables = "[]",
        )
        return try {
            val result = session.start(INIT_TIMEOUT_MS)
            if (!result.ok) {
                GlassLog.i("ext init kind=${kind?.id ?: "auto"} ok=false ms=${System.currentTimeMillis() - started}")
                ExtInspect(kind, null, initErrorText(result))
            } else {
                val data = result.data
                val detected = ExtKind.of(data?.optString("kind")) ?: kind
                val meta = metaFromJson(data?.optJSONObject("meta"))
                if (detected == null || meta == null) {
                    GlassLog.i("ext init kind=${kind?.id ?: "auto"} ok=false ms=${System.currentTimeMillis() - started}")
                    ExtInspect(kind, null, "插件元数据无效")
                } else {
                    GlassLog.i("ext init kind=${detected.id} ok=true ms=${System.currentTimeMillis() - started}")
                    ExtInspect(detected, meta, "")
                }
            }
        } catch (t: Throwable) {
            GlassLog.i("ext init kind=${kind?.id ?: "auto"} ok=false ms=${System.currentTimeMillis() - started}")
            ExtInspect(kind, null, shortError(t, "解析失败"))
        } finally {
            session.close()
        }
    }

    /**
     * Create a live adapter for [source]. Re-opening the same source id replaces
     * the old session (the old adapter becomes unusable).
     */
    fun open(ctx: Context, source: ExtSource, script: String): ExtOpened {
        if (script.isBlank()) return ExtOpened(error = "脚本为空")
        if (utf8Size(script) > ExtKeys.MAX_SCRIPT_BYTES) return ExtOpened(error = "脚本过大（上限 1 MiB）")
        try {
            ensureQuickJs()
        } catch (t: Throwable) {
            return ExtOpened(error = "QuickJS 运行时不可用")
        }
        val started = System.currentTimeMillis()
        val appContext = runCatching { ctx.applicationContext ?: ctx }.getOrNull()
        val session = ExtSession(
            name = source.id,
            ctx = appContext,
            script = script,
            requestedKind = source.kind.id,
            sourceName = source.name,
            userVariables = source.userVariables,
        )
        // Replace any existing session for this id before starting the new worker.
        sessions.put(source.id, session)?.close()
        val result = try {
            session.start(INIT_TIMEOUT_MS)
        } catch (t: Throwable) {
            sessions.remove(source.id, session)
            session.close()
            GlassLog.w("ext init kind=${source.kind.id} ok=false ms=${System.currentTimeMillis() - started}")
            return ExtOpened(error = "音源启动失败")
        }
        if (!result.ok) {
            sessions.remove(source.id, session)
            session.close()
            val error = initErrorText(result)
            GlassLog.w("ext init kind=${source.kind.id} ok=false ms=${System.currentTimeMillis() - started} err=$error")
            return ExtOpened(error = error)
        }
        val data = result.data
        val meta = metaFromJson(data?.optJSONObject("meta"))
        if (meta == null || meta.name.isBlank()) {
            sessions.remove(source.id, session)
            session.close()
            GlassLog.w("ext init kind=${source.kind.id} ok=false err=meta")
            return ExtOpened(error = "插件元数据无效")
        }
        val platformInfo = parseLxPlatforms(data?.optJSONObject("platforms"))
        val adapter: ExtAdapter = try {
            when (source.kind) {
                ExtKind.MUSICFREE -> MusicFreeAdapter(session, source, meta)
                ExtKind.LX -> LxAdapter(session, source, meta, platformInfo)
            }
        } catch (t: Throwable) {
            sessions.remove(source.id, session)
            session.close()
            return ExtOpened(error = "音源适配器初始化失败")
        }
        GlassLog.i("ext init kind=${source.kind.id} ok=true ms=${System.currentTimeMillis() - started}")
        return ExtOpened(adapter = adapter, meta = meta, error = "")
    }

    /** Remove and close only this session, never a newer one opened for the same source id. */
    fun closeSession(session: ExtSession) {
        sessions.entries.removeIf { it.value === session }
        session.close()
    }

    /** Close every live source. The object can still be used again afterwards. */
    fun close() {
        for (id in sessions.keys.toList()) sessions.remove(id)?.close()
    }

    private fun initErrorText(result: CallResult): String = when (result.error) {
        "timeout" -> "初始化超时（${INIT_TIMEOUT_MS / 1000} 秒）"
        "closed" -> "音源已关闭"
        "busy" -> "运行时繁忙"
        else -> shortText(result.error.ifBlank { "初始化失败" })
    }

    private fun utf8Size(text: String): Int = text.toByteArray(Charsets.UTF_8).size
}

// -----------------------------------------------------------------------------
// Public helper data shared with the adapters
// -----------------------------------------------------------------------------

internal class CallResult(val ok: Boolean, val data: JSONObject?, val error: String)

internal data class LxSourceInfo(
    val name: String,
    val qualities: List<String>,
    val actions: List<String>,
)

internal fun buildSearchPayload(query: ExtQuery, page: Int, limit: Int, timeoutMs: Int?): JSONObject {
    val q = JSONObject()
        .put("title", query.title)
        .put("artist", query.artist)
        .put("album", query.album)
        .put("ms", query.ms)
        .put("qqMid", query.qqMid)
        .put("keyword", query.keyword)
    return JSONObject()
        .put("query", q)
        .put("keyword", query.keyword)
        .put("page", page.coerceAtLeast(1))
        .put("limit", limit.coerceIn(1, 100))
        .also { if (timeoutMs != null) it.put("timeoutMs", timeoutMs) }
}

internal fun shortText(raw: String, fallback: String = "失败"): String {
    // Errors end up in logs and UI; keep them short and free of URLs/credentials
    // that plugins may include in thrown messages.
    val cleaned = raw
        .replace(Regex("(?i)https?://\\S+"), "<url>")
        .replace(Regex("(?i)\\b(authorization|cookie|set-cookie)\\b\\s*[:=]\\s*\\S+"), "\$1=<redacted>")
        .replace(Regex("[\\r\\n\\t]+"), " ")
        .replace(Regex("\\s{2,}"), " ")
        .trim()
    val text = cleaned.ifBlank { fallback }
    return if (text.length > 160) text.take(160) else text
}

internal fun shortError(error: Throwable, fallback: String = "失败"): String {
    val name = error.javaClass.simpleName
    val message = error.message?.trim().orEmpty()
    return shortText(if (message.isBlank()) name else "$name: $message", fallback)
}

internal fun readableError(result: CallResult, fallback: String): String = when (result.error) {
    "timeout" -> "执行超时"
    "closed" -> "音源已关闭"
    "busy" -> "运行时繁忙"
    else -> shortText(result.error.ifBlank { fallback }, fallback)
}

internal fun isHttpUrl(raw: String): Boolean {
    val text = raw.trim()
    if (text.length !in 8..4096) return false
    if (!text.startsWith("http://", true) && !text.startsWith("https://", true)) return false
    return text.toHttpUrlOrNull() != null
}

internal fun headersFromJson(obj: JSONObject?): Map<String, String> {
    if (obj == null) return emptyMap()
    val out = LinkedHashMap<String, String>()
    val keys = obj.keys()
    var count = 0
    var total = 0
    while (keys.hasNext() && count < 16) {
        val rawName = keys.next()
        val name = rawName.trim()
        if (name.isEmpty() || name.length > 64) continue
        val lower = name.lowercase(Locale.US)
        if (lower == "host" || lower == "content-length" || lower == "connection" || lower == "upgrade" ||
            lower.startsWith("proxy-") || lower == "transfer-encoding" || lower == "keep-alive" ||
            lower == "te" || lower == "trailer") continue
        val value = obj.opt(rawName)
        if (value == null || value == JSONObject.NULL) continue
        val text = if (value is String) value
            else if (value is Number || value is Boolean) value.toString() else continue
        if (text.length > 1024) continue
        if (total + name.length + text.length > 8192) break
        out[name] = text
        total += name.length + text.length
        count++
    }
    return out
}

internal fun candidatePageFrom(result: CallResult, source: ExtSource, limit: Int): ExtSearchPage {
    if (!result.ok) return ExtSearchPage(error = readableError(result, "搜索失败"), end = true)
    val data = result.data ?: return ExtSearchPage(error = "返回数据无效", end = true)
    val array = data.optJSONArray("items") ?: JSONArray()
    val items = ArrayList<ExtCandidate>(minOf(array.length(), 100))
    val count = minOf(array.length(), 200)
    for (i in 0 until count) {
        val item = array.optJSONObject(i) ?: continue
        val title = item.optString("title").trim()
        if (title.isEmpty()) continue
        val artists = ArrayList<String>(4)
        item.optJSONArray("artists")?.let { arr ->
            for (j in 0 until minOf(arr.length(), 20)) {
                val name = arr.optString(j).trim()
                if (name.isNotEmpty()) artists.add(name.take(120))
            }
        }
        val platform = item.optString("platform").trim().take(60)
        var key = item.optString("key").trim()
        if (key.isEmpty()) {
            key = "fb:${platform}:${title.hashCode()}:${artists.joinToString("/").hashCode()}"
        }
        val qualitys = ArrayList<String>(6)
        item.optJSONArray("qualitys")?.let { arr ->
            for (j in 0 until minOf(arr.length(), 12)) {
                val q = arr.optString(j).trim()
                if (q.isNotEmpty()) qualitys.add(q.take(32))
            }
        }
        val raw = item.optString("raw", "{}").ifBlank { "{}" }
        items.add(
            ExtCandidate(
                sourceId = source.id,
                sourceName = source.name,
                kind = source.kind,
                key = key.take(200),
                title = title.take(300),
                artists = artists,
                album = item.optString("album").trim().take(300),
                ms = item.optLong("ms", 0L).coerceAtLeast(0L),
                platform = platform,
                raw = raw,
                qualitys = qualitys,
            ),
        )
    }
    val error = if (items.isEmpty()) shortText(data.optString("error"), "") else ""
    val end = data.optBoolean("end", items.size < limit)
    return ExtSearchPage(items = items, end = end, error = error)
}

internal fun resolvedFrom(result: CallResult, kindId: String, allowHeaders: Boolean): ExtResolved? {
    if (!result.ok) {
        GlassLog.i("ext resolve kind=$kindId ok=false err=${readableError(result, "取址失败")}")
        return null
    }
    val data = result.data ?: return null
    val url = data.optString("url").trim()
    if (!isHttpUrl(url)) {
        GlassLog.i("ext resolve kind=$kindId ok=false err=invalid_url")
        return null
    }
    val headers = if (allowHeaders) headersFromJson(data.optJSONObject("headers")) else emptyMap()
    val quality = data.optString("quality").trim().take(32)
    GlassLog.i("ext resolve kind=$kindId ok=true quality=$quality")
    return ExtResolved(url = url, headers = headers, format = "", size = 0L, mime = "", quality = quality, expiresAt = 0L)
}

internal fun parseLxPlatforms(json: JSONObject?): Map<String, LxSourceInfo> {
    val out = LinkedHashMap<String, LxSourceInfo>()
    if (json == null) return out
    val keys = json.keys()
    while (keys.hasNext() && out.size < 12) {
        val key = keys.next()
        if (key == "local") continue
        val obj = json.optJSONObject(key) ?: continue
        out[key] = LxSourceInfo(
            name = obj.optString("name").trim().take(80),
            qualities = stringArray(obj, "qualitys"),
            actions = stringArray(obj, "actions"),
        )
    }
    return out
}

private fun stringArray(obj: JSONObject, key: String): List<String> {
    val arr = obj.optJSONArray(key) ?: return emptyList()
    val out = ArrayList<String>(arr.length())
    for (i in 0 until minOf(arr.length(), 12)) {
        val value = arr.optString(i).trim()
        if (value.isNotEmpty()) out.add(value.take(32))
    }
    return out
}

private fun metaFromJson(json: JSONObject?): ExtMeta? {
    if (json == null) return null
    val name = json.optString("name").trim()
    if (name.isEmpty()) return null
    fun list(key: String): List<String> {
        val arr = json.optJSONArray(key) ?: return emptyList()
        val out = ArrayList<String>(arr.length())
        for (i in 0 until minOf(arr.length(), 12)) {
            val value = arr.optString(i).trim()
            if (value.isNotEmpty()) out.add(value.take(64))
        }
        return out
    }
    return ExtMeta(
        name = name.take(80),
        version = json.optString("version").trim().take(40),
        author = json.optString("author").trim().take(80),
        description = json.optString("description").trim().take(400),
        homepage = json.optString("homepage").trim().take(300),
        platforms = list("platforms"),
        qualities = list("qualities"),
        actions = list("actions"),
        userVariables = json.optString("userVariables", "[]").take(8192),
    )
}

// -----------------------------------------------------------------------------
// Adapter base
// -----------------------------------------------------------------------------

internal abstract class ExtJsAdapter(
    protected val session: ExtSession,
    override val source: ExtSource,
    override val meta: ExtMeta,
) : ExtAdapter {
    private val lock = ReentrantLock()
    private val adapterClosed = AtomicBoolean(false)

    protected fun invoke(entry: String, payload: JSONObject, timeoutMs: Int, sensitive: List<String>): CallResult {
        if (adapterClosed.get()) return CallResult(false, null, "closed")
        return lock.withLock {
            if (adapterClosed.get()) CallResult(false, null, "closed")
            else session.call(entry, payload, timeoutMs, sensitive)
        }
    }

    override fun close() {
        if (adapterClosed.compareAndSet(false, true)) ExtRuntime.closeSession(session)
    }
}

// -----------------------------------------------------------------------------
// Session: worker thread + QuickJS context + bridges
// -----------------------------------------------------------------------------

internal class ExtSession(
    private val name: String,
    private val ctx: Context?,
    private val script: String,
    private val requestedKind: String,
    private val sourceName: String,
    private val userVariables: String,
) {
    private class Pending(val id: Long) {
        val latch = CountDownLatch(1)
        @Volatile private var ok = false
        @Volatile private var payload: String? = null
        @Volatile private var error: String? = null
        private val done = AtomicBoolean(false)

        fun complete(ok: Boolean, payload: String?, error: String?) {
            if (!done.compareAndSet(false, true)) return
            this.ok = ok
            this.payload = payload
            this.error = error
            latch.countDown()
        }

        fun toResult(): CallResult {
            val text = payload
            val parsed = if (text.isNullOrEmpty()) null else runCatching { JSONObject(text) }.getOrNull()
            if (ok) {
                return if (parsed != null) CallResult(true, parsed, "")
                else CallResult(false, null, "返回数据无效")
            }
            val message = parsed?.optString("error")?.takeIf { it.isNotBlank() } ?: error ?: "failed"
            return CallResult(false, parsed, shortText(message))
        }
    }

    private val queue = LinkedBlockingQueue<Runnable>()
    private val pending = ConcurrentHashMap<Long, Pending>()
    private val closed = AtomicBoolean(false)
    private val started = AtomicBoolean(false)
    private val running = AtomicBoolean(false)
    private val nextReq = AtomicLong(1L)
    private val httpCalls = ConcurrentHashMap<Int, Call>()
    private val timers = ConcurrentHashMap<Int, ScheduledFuture<*>>()
    @Volatile private var context: QuickJSContext? = null
    @Volatile private var initFailure: String? = null
    @Volatile private var lastHttpStatus: Int = 0

    private val initPayload: String = JSONObject()
        .put("kind", requestedKind)
        .put("sourceName", sourceName)
        .put("userVariables", userVariables)
        .toString()

    private val thread = Thread({ runWorker() }, "yinli-ext-$name").apply { isDaemon = true }

    // Log rate limiting / redaction state.
    private val logLock = Any()
    private var logWindowStart = 0L
    private var logWindowCount = 0
    private val recentLogs = HashMap<String, Long>()
    private val redactions = ArrayList<String>()

    val isClosed: Boolean get() = closed.get()

    /** Starts the worker and waits for the first init/inspect result. */
    fun start(timeoutMs: Long): CallResult {
        if (!started.compareAndSet(false, true)) return CallResult(false, null, "already_started")
        val first = Pending(0L)
        pending[0L] = first
        try {
            thread.start()
        } catch (t: Throwable) {
            pending.remove(0L)
            return CallResult(false, null, "thread")
        }
        val finished = first.latch.await(timeoutMs, TimeUnit.MILLISECONDS)
        if (!finished) {
            pending.remove(0L)
            return CallResult(false, null, "timeout")
        }
        return first.toResult()
    }

    /** Blocking JS entry call. Caller serializes calls per adapter. */
    fun call(entry: String, payload: JSONObject, timeoutMs: Int, sensitive: List<String> = emptyList()): CallResult {
        if (closed.get()) return CallResult(false, null, "closed")
        initFailure?.let { return CallResult(false, null, it) }
        addRedactions(sensitive)
        val reqId = nextReq.getAndIncrement()
        val p = Pending(reqId)
        pending[reqId] = p
        val payloadJson = payload.toString()
        val accepted = queue.offer(Runnable { evalEntry(entry, reqId, payloadJson) })
        if (!accepted) {
            pending.remove(reqId)
            return CallResult(false, null, "busy")
        }
        val wait = timeoutMs.coerceIn(200, 60000).toLong()
        val finished = p.latch.await(wait, TimeUnit.MILLISECONDS)
        if (!finished) {
            pending.remove(reqId)
            return CallResult(false, null, "timeout")
        }
        return p.toResult()
    }

    /** Idempotent, non-blocking. Pending callers are released with "closed". */
    fun close() {
        if (!closed.compareAndSet(false, true)) return
        for (p in pending.values) p.complete(false, null, "closed")
        pending.clear()
        for (future in timers.values) runCatching { future.cancel(false) }
        timers.clear()
        for (call in httpCalls.values) runCatching { call.cancel() }
        httpCalls.clear()
        if (started.get()) {
            queue.offer(Runnable {
                running.set(false)
                closeContext()
            })
        }
    }

    fun registerHttpCall(reqId: Int, call: Call) {
        httpCalls[reqId] = call
        if (closed.get()) {
            httpCalls.remove(reqId)
            runCatching { call.cancel() }
        }
    }

    fun unregisterHttpCall(reqId: Int, call: Call) {
        httpCalls.remove(reqId, call)
    }

    /** Called from HTTP threads. Queues a JS delivery onto the worker thread. */
    fun deliverHttpResult(reqId: Int, resultJson: String) {
        if (closed.get()) return
        runCatching { JSONObject(resultJson).optInt("status", 0) }.getOrNull()?.let {
            if (it >= 400) lastHttpStatus = it
        }
        queue.offer(Runnable {
            if (closed.get()) return@Runnable
            val c = context ?: return@Runnable
            try {
                c.getGlobalObject().setProperty("__yinliHttpPayload", resultJson)
                c.evaluate("globalThis.__yinliHttpDone($reqId, globalThis.__yinliHttpPayload)", "yinli-http.js")
            } catch (t: Throwable) {
                logInternal("http callback failed: " + shortError(t))
                // A plugin whose initialization promise rejects (for example its backend
                // answered 429) never sends `inited`; fail the pending init with the
                // script's own message instead of waiting for the 7s timer.
                val init = pending.remove(0L)
                if (init != null) init.complete(false, errorJson(initRejection(t)), null)
            }
        })
    }

    private fun initRejection(error: Throwable): String {
        var text = error.message.orEmpty()
        text = text.substringAfter("UnhandledPromiseRejectionException:", text)
        text = text.substringAfter("Error:", text)
        text = text.substringBefore(" at ")
        val base = shortText(text.trim(), "脚本初始化失败")
        return if (lastHttpStatus >= 400) shortText("$base（HTTP $lastHttpStatus）") else base
    }

    private fun runWorker() {
        running.set(true)
        val c: QuickJSContext
        try {
            c = QuickJSContext.create()
            context = c
            c.setMemoryLimit(32 * 1024 * 1024)
            c.setMaxStackSize(1024 * 1024)
            c.setEnableStackTrace(false)
            bind(c)
            c.getGlobalObject().setProperty("__yinliSource", script)
            evalAsset(c, "libs.js")
            evalAsset(c, "runtime.js")
            if (requestedKind != "mf") evalAsset(c, "lxsearch.js")
        } catch (t: Throwable) {
            val message = "初始化失败: " + shortError(t)
            initFailure = message
            pending.remove(0L)?.complete(false, errorJson(message), null)
            logInternal(message)
            closeContext()
            running.set(false)
            return
        }
        if (!closed.get()) {
            evalEntry("init", 0L, initPayload)
        }
        try {
            while (running.get()) {
                val task = queue.take()
                try {
                    task.run()
                } catch (t: Throwable) {
                    logInternal("worker task failed: " + shortError(t))
                }
            }
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
        } finally {
            closeContext()
        }
    }

    private fun closeContext() {
        val c = context ?: return
        context = null
        runCatching { c.close() }.onFailure { logInternal("context close failed: " + shortError(it)) }
    }

    private fun evalAsset(c: QuickJSContext, asset: String) {
        val code = ExtAssets.load(ctx, asset)
        c.evaluate(code, "yinli-$asset")
    }

    private fun evalEntry(kind: String, reqId: Long, payloadJson: String) {
        val c = context
        if (c == null || closed.get()) {
            pending.remove(reqId)?.complete(false, errorJson("closed"), null)
            return
        }
        try {
            c.getGlobalObject().setProperty("__yinliEntryPayload", payloadJson)
            val code = "globalThis.__yinli_entry(${JSONObject.quote(kind)},$reqId,globalThis.__yinliEntryPayload)"
            c.evaluate(code, "yinli-entry.js")
        } catch (t: Throwable) {
            val msg = "脚本执行失败: " + shortError(t)
            pending.remove(reqId)?.complete(false, errorJson(msg), null)
            logInternal(msg)
        }
    }

    private fun bind(c: QuickJSContext) {
        val global = c.getGlobalObject()
        global.setProperty("__yinli_complete", jsCall { args ->
            val reqId = anyToLong(args.getOrNull(0))
            if (reqId != null) {
                val ok = anyToBoolean(args.getOrNull(1))
                val payload = anyToString(args.getOrNull(2))
                pending.remove(reqId)?.complete(ok, payload.ifEmpty { if (ok) "{}" else "" }, if (ok) null else "failed")
            }
            null
        })
        global.setProperty("__yinli_http", jsCall { args ->
            val reqId = anyToInt(args.getOrNull(0))
            val spec = anyToString(args.getOrNull(1))
            if (reqId != null) {
                try {
                    ExtHttp.submit(this, reqId, spec)
                } catch (t: Throwable) {
                    deliverHttpResult(reqId, ExtHttp.errorResult("network", null).toString())
                }
            }
            null
        })
        global.setProperty("__yinli_timer", jsCall { args ->
            val id = anyToInt(args.getOrNull(0))
            val delay = anyToLong(args.getOrNull(1)) ?: 0L
            if (id != null) scheduleTimer(id, delay)
            null
        })
        global.setProperty("__yinli_clearTimer", jsCall { args ->
            val id = anyToInt(args.getOrNull(0))
            if (id != null) {
                timers.remove(id)?.cancel(false)
            }
            null
        })
        global.setProperty("__yinli_crypto", jsCall { args ->
            ExtCrypto.handle(anyToString(args.getOrNull(0)))
        })
        global.setProperty("__yinli_log", jsCall { args ->
            logJs(anyToString(args.getOrNull(0)), anyToString(args.getOrNull(1)), anyToString(args.getOrNull(2)))
            null
        })
    }

    /** Explicit SAM adapter so Java varargs are passed to Kotlin as an array. */
    private fun jsCall(block: (Array<out Any?>) -> Any?): JSCallFunction = object : JSCallFunction {
        override fun call(vararg args: Any?): Any? = block(args)
    }

    private fun scheduleTimer(id: Int, delayMs: Long) {
        if (closed.get()) return
        timers.remove(id)?.cancel(false)
        val delay = delayMs.coerceIn(0L, 120000L)
        try {
            val future = ExtRuntimeTimers.schedule({
                if (!closed.get()) queue.offer(Runnable { deliverTimer(id) })
            }, delay)
            if (future != null) timers[id] = future
        } catch (t: Throwable) {
            logInternal("timer schedule failed: " + shortError(t))
        }
    }

    private fun deliverTimer(id: Int) {
        if (closed.get()) return
        timers.remove(id)
        val c = context ?: return
        try {
            c.evaluate("globalThis.__yinliTimerDone($id)", "yinli-timer.js")
        } catch (t: Throwable) {
            logInternal("timer callback failed: " + shortError(t))
        }
    }

    // ---- logging -----------------------------------------------------------

    fun addRedactions(terms: List<String>) {
        if (terms.isEmpty()) return
        synchronized(logLock) {
            for (term in terms) {
                val value = term.trim()
                if (value.length < 2 || value.length > 120) continue
                if (redactions.contains(value)) continue
                redactions.add(value)
                if (redactions.size > 16) redactions.removeAt(0)
            }
        }
    }

    private fun sanitizeLog(input: String, sensitive: Boolean): String {
        var text = input.replace(Regex("[\\r\\n\\t]+"), " ").replace(Regex("\\s{2,}"), " ")
        if (sensitive) {
            text = text.replace(Regex("(?i)https?://\\S+"), "<url>")
            text = text.replace(Regex("(?i)\\b(authorization|cookie|set-cookie|proxy-authorization)\\b\\s*[:=]\\s*\\S+"), "$1=<redacted>")
            synchronized(logLock) {
                for (term in redactions) {
                    if (term.length >= 2) text = text.replace(term, "<q>")
                }
            }
        }
        text = text.trim()
        return if (text.length > 240) text.take(240) else text
    }

    private fun logJs(levelRaw: String, tagRaw: String, messageRaw: String) {
        val level = when (levelRaw.lowercase(Locale.US)) {
            "error" -> "error"
            "warn", "warning" -> "warn"
            "debug" -> "debug"
            else -> "info"
        }
        val tag = tagRaw.replace(Regex("[^A-Za-z0-9_.-]"), "").take(24).ifEmpty { "js" }
        val message = sanitizeLog(messageRaw, sensitive = true)
        if (message.isEmpty()) return
        val now = System.currentTimeMillis()
        synchronized(logLock) {
            if (now - logWindowStart > 10_000L) {
                logWindowStart = now
                logWindowCount = 0
            }
            if (logWindowCount >= 20) return
            val key = "$level|$tag|$message"
            val last = recentLogs[key]
            if (last != null && now - last < 30_000L) return
            recentLogs[key] = now
            if (recentLogs.size > 128) {
                val iterator = recentLogs.entries.iterator()
                while (iterator.hasNext()) {
                    if (now - iterator.next().value > 60_000L) iterator.remove()
                }
            }
            logWindowCount++
        }
        val line = "ext js $level [$tag] $message"
        if (level == "warn" || level == "error") GlassLog.w(line) else GlassLog.i(line)
    }

    private fun logInternal(message: String) {
        GlassLog.w("ext runtime " + sanitizeLog(message, sensitive = true))
    }

    private fun errorJson(message: String): String {
        return runCatching { JSONObject().put("error", shortText(message)).toString() }.getOrDefault("{\"error\":\"failed\"}")
    }

    private fun anyToLong(value: Any?): Long? = when (value) {
        is Number -> value.toLong()
        is String -> value.trim().toLongOrNull()
        is Boolean -> if (value) 1L else 0L
        else -> null
    }

    private fun anyToInt(value: Any?): Int? = anyToLong(value)?.toInt()

    private fun anyToBoolean(value: Any?): Boolean = when (value) {
        is Boolean -> value
        is Number -> value.toInt() != 0
        is String -> value == "1" || value.equals("true", ignoreCase = true)
        else -> false
    }

    private fun anyToString(value: Any?): String = when (value) {
        null, JSONObject.NULL -> ""
        is String -> value
        else -> value.toString()
    }
}

// -----------------------------------------------------------------------------
// Assets: module APK assets/ext/*.js with context fallbacks, cached in memory
// -----------------------------------------------------------------------------

private object ExtAssets {
    private const val MAX_ASSET_BYTES = 16 * 1024 * 1024
    private val cache = ConcurrentHashMap<String, String>()

    fun load(ctx: Context?, name: String): String {
        cache[name]?.let { return it }
        val text = read(ctx, name)
        cache.putIfAbsent(name, text)
        return cache[name] ?: text
    }

    private fun read(ctx: Context?, name: String): String {
        val assetPath = "assets/ext/$name"
        val apk = moduleApk()
        if (apk != null && apk.isFile) {
            val fromZip = runCatching {
                ZipFile(apk).use { zip ->
                    val entry = zip.getEntry(assetPath) ?: return@use null
                    if (entry.size > MAX_ASSET_BYTES) throw IllegalStateException("asset too large")
                    zip.getInputStream(entry).bufferedReader(Charsets.UTF_8).use { it.readText() }
                }
            }.getOrNull()
            if (fromZip != null) return fromZip
        }
        if (ctx != null) {
            runCatching {
                ctx.assets.open("ext/$name").bufferedReader(Charsets.UTF_8).use { it.readText() }
            }.getOrNull()?.let { return it }
            runCatching {
                val module = ctx.createPackageContext("io.github.whitemoon319.yinli", 0)
                module.assets.open("ext/$name").bufferedReader(Charsets.UTF_8).use { it.readText() }
            }.getOrNull()?.let { return it }
        }
        runCatching {
            val stream = ExtRuntime::class.java.classLoader?.getResourceAsStream(assetPath)
                ?: return@runCatching null
            stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrNull()?.let { return it }
        throw IllegalStateException("缺少运行时资源 $name")
    }

    private fun moduleApk(): File? {
        val location = runCatching { ExtRuntime::class.java.protectionDomain?.codeSource?.location }.getOrNull() ?: return null
        return runCatching {
            if (location.protocol == "file") File(location.toURI())
            else File(URLDecoder.decode(location.path, "UTF-8"))
        }.getOrNull()
    }
}

// -----------------------------------------------------------------------------
// Native HTTP (independent OkHttpClient, 6 MiB cap, cleartext fallback)
// -----------------------------------------------------------------------------

private object ExtHttp {
    private const val MAX_RESPONSE_BYTES = 6 * 1024 * 1024
    private const val MAX_REQUEST_BYTES = 8 * 1024 * 1024
    private const val MAX_HEADERS = 48
    private const val MAX_HEADER_NAME = 128
    private const val MAX_HEADER_VALUE = 8192
    private const val MAX_HEADER_TOTAL = 65536

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .cookieJar(CookieJar.NO_COOKIES)
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .callTimeout(30, TimeUnit.SECONDS)
            .build()
    }
    private val noRedirectClient: OkHttpClient by lazy {
        client.newBuilder().followRedirects(false).followSslRedirects(false).build()
    }

    // ThreadPoolExecutor with core=0 does not grow past one worker until the
    // queue fills. Multiple sources (each fanning out to five LX catalogues)
    // then serialised behind a single HTTP worker and every 3s search timed
    // out. Keep a real core pool so concurrent source searches stay concurrent.
    private val pool: ThreadPoolExecutor by lazy {
        ThreadPoolExecutor(
            16, 48, 30L, TimeUnit.SECONDS, LinkedBlockingQueue<Runnable>(512),
            ThreadFactory { r -> Thread(r, "yinli-ext-http").apply { isDaemon = true } },
        ).apply { allowCoreThreadTimeOut(true) }
    }
    // Built-in catalogue search requests (used by every LX source) must not
    // queue behind slow plugin initialisation probes. Keep a dedicated pool
    // for the five known search endpoints so the picker's per-source search
    // still answers quickly while real sources probe their own backends.
    private val searchPool: ThreadPoolExecutor by lazy {
        ThreadPoolExecutor(
            16, 32, 30L, TimeUnit.SECONDS, LinkedBlockingQueue<Runnable>(256),
            ThreadFactory { r -> Thread(r, "yinli-ext-search").apply { isDaemon = true } },
        ).apply { allowCoreThreadTimeOut(true) }
    }

    private fun isBuiltinSearch(raw: String): Boolean {
        val url = raw.toHttpUrlOrNull() ?: return false
        val host = url.host.lowercase(Locale.US)
        val path = url.encodedPath
        return (host == "search.kuwo.cn" && path == "/r.s") ||
            (host == "songsearch.kugou.com" && path.startsWith("/song_search_v2")) ||
            (host == "c.y.qq.com" && path.contains("client_search_cp")) ||
            (host == "music.163.com" && path.startsWith("/api/v1/search/get")) ||
            (host == "jadeite.migu.cn" && path.contains("searchAll"))
    }

    private class Prepared(
        val session: ExtSession,
        val reqId: Int,
        val method: String,
        val headers: List<Pair<String, String>>,
        val body: ByteArray?,
        val binary: Boolean,
        val redirect: Boolean,
        val timeoutMs: Long,
    )

    fun submit(session: ExtSession, reqId: Int, specJson: String) {
        if (session.isClosed) return
        try {
            val url = runCatching { JSONObject(specJson).optString("url") }.getOrDefault("")
            val executor = if (isBuiltinSearch(url)) searchPool else pool
            executor.execute {
                if (session.isClosed) return@execute
                runTask(session, reqId, specJson)
            }
        } catch (e: RejectedExecutionException) {
            session.deliverHttpResult(reqId, errorResult("busy", null).toString())
        }
    }

    private fun runTask(session: ExtSession, reqId: Int, specJson: String) {
        val pair: Pair<HttpUrl, Prepared> = try {
            val spec = JSONObject(specJson)
            val urlText = spec.optString("url").trim()
            val url = if (urlText.isEmpty() || urlText.length > 8192) null else urlText.toHttpUrlOrNull()
            if (url == null || (url.scheme != "http" && url.scheme != "https")) {
                session.deliverHttpResult(reqId, errorResult("invalid", url?.toString()).toString())
                return
            }
            val method = spec.optString("method", "GET").trim().uppercase(Locale.US)
            if (method !in ALLOWED_METHODS) {
                session.deliverHttpResult(reqId, errorResult("invalid", url.toString()).toString())
                return
            }
            val headers = parseHeaders(spec.optJSONObject("headers"))
            if (headers == null) {
                session.deliverHttpResult(reqId, errorResult("invalid", url.toString()).toString())
                return
            }
            val body = parseBody(spec, method)
            if (body === TOO_LARGE) {
                session.deliverHttpResult(reqId, errorResult("too_large", url.toString()).toString())
                return
            }
            url to Prepared(
                session = session,
                reqId = reqId,
                method = method,
                headers = headers,
                body = body,
                binary = spec.optBoolean("binary", false),
                redirect = spec.optBoolean("redirect", true),
                timeoutMs = spec.optLong("timeoutMs", 15000L).coerceIn(300L, 30000L),
            )
        } catch (t: Throwable) {
            session.deliverHttpResult(reqId, errorResult("invalid", null).toString())
            return
        }
        execute(pair.first, pair.second, attempt = 0)
    }

    private fun execute(url: HttpUrl, p: Prepared, attempt: Int) {
        try {
            val result = executeOnce(url, p)
            p.session.deliverHttpResult(p.reqId, result.toString())
        } catch (t: Throwable) {
            if (attempt == 0 && url.scheme == "http" && url.port == 80 && isCleartextFailure(t)) {
                // QQ's host process may not allow cleartext. Try once on the default
                // HTTPS port for http://host/... (never for arbitrary ports).
                GlassLog.i("ext http cleartext fallback attempt")
                val httpsUrl = url.newBuilder().scheme("https").port(443).build()
                try {
                    val result = executeOnce(httpsUrl, p)
                    p.session.deliverHttpResult(p.reqId, result.toString())
                    GlassLog.i("ext http cleartext fallback ok=true")
                    return
                } catch (t2: Throwable) {
                    GlassLog.w("ext http cleartext fallback ok=false err=${errorCategory(t2)}")
                    p.session.deliverHttpResult(p.reqId, errorResult("cleartext", url.toString(), p.binary).toString())
                    return
                }
            }
            val category = errorCategory(t)
            // Host only: no URL path/query, headers or body may reach the log.
            GlassLog.w("ext http failed host=${url.host} category=$category")
            p.session.deliverHttpResult(p.reqId, errorResult(category, url.toString(), p.binary).toString())
        }
    }

    private fun executeOnce(url: HttpUrl, p: Prepared): JSONObject {
        val builder = Request.Builder().url(url)
        var contentType: okhttp3.MediaType? = null
        for ((name, value) in p.headers) {
            if (name.equals("Content-Type", ignoreCase = true)) {
                contentType = value.toMediaTypeOrNull()
                continue
            }
            builder.addHeader(name, value)
        }
        var body: RequestBody? = null
        if (p.method != "GET" && p.method != "HEAD") {
            body = (p.body ?: ByteArray(0)).toRequestBody(contentType)
        }
        builder.method(p.method, body)
        val http = if (p.redirect) client else noRedirectClient
        val call = http.newCall(builder.build())
        p.session.registerHttpCall(p.reqId, call)
        try {
            call.timeout().timeout(p.timeoutMs, TimeUnit.MILLISECONDS)
            val startedAt = System.currentTimeMillis()
            call.execute().use { response ->
                if (response.code >= 400) {
                    // Host + status only (no path/query/headers); helps diagnose rate-limited
                    // or blocked source backends without leaking song queries or credentials.
                    GlassLog.w("ext http status host=${response.request.url.host} code=${response.code}")
                }
                var tooLarge = false
                var bytes = ByteArray(0)
                val responseBody = response.body
                if (responseBody != null) {
                    val stream = responseBody.byteStream()
                    val out = ByteArrayOutputStream()
                    val buffer = ByteArray(16 * 1024)
                    var total = 0
                    try {
                        while (true) {
                            val n = stream.read(buffer)
                            if (n < 0) break
                            total += n
                            if (total > MAX_RESPONSE_BYTES) {
                                tooLarge = true
                                break
                            }
                            out.write(buffer, 0, n)
                        }
                    } finally {
                        runCatching { stream.close() }
                    }
                    if (!tooLarge) bytes = out.toByteArray()
                }
                val headers = JSONObject()
                for (headerName in response.headers.names()) {
                    val lower = headerName.lowercase(Locale.US)
                    val values = response.headers.values(headerName)
                    if (values.isEmpty()) continue
                    val joined = if (lower == "set-cookie") values.joinToString("\n") else values.joinToString(", ")
                    headers.put(lower, joined)
                }
                val finalUrl = response.request.url.toString()
                val elapsed = System.currentTimeMillis() - startedAt
                if (elapsed >= 1500L && isBuiltinSearch(finalUrl)) {
                    GlassLog.i("ext http slow host=${response.request.url.host} ms=$elapsed")
                }
                if (tooLarge) {
                    return JSONObject()
                        .put("ok", false)
                        .put("status", response.code)
                        .put("statusText", response.message)
                        .put("headers", headers)
                        .put("body", "")
                        .put("base64", false)
                        .put("url", finalUrl)
                        .put("error", "too_large")
                }
                val encodedBody = if (p.binary) Base64.getEncoder().encodeToString(bytes) else String(bytes, Charsets.UTF_8)
                return JSONObject()
                    .put("ok", true)
                    .put("status", response.code)
                    .put("statusText", response.message)
                    .put("headers", headers)
                    .put("body", encodedBody)
                    .put("base64", p.binary)
                    .put("url", finalUrl)
                    .put("error", "")
            }
        } finally {
            p.session.unregisterHttpCall(p.reqId, call)
        }
    }

    private fun parseHeaders(obj: JSONObject?): List<Pair<String, String>>? {
        if (obj == null) return emptyList()
        if (obj.length() > MAX_HEADERS) return null
        val out = ArrayList<Pair<String, String>>(obj.length())
        var total = 0
        val keys = obj.keys()
        while (keys.hasNext()) {
            val rawName = keys.next()
            val name = rawName.trim()
            if (name.isEmpty() || name.length > MAX_HEADER_NAME) return null
            if (!HEADER_NAME.matches(name)) return null
            val lower = name.lowercase(Locale.US)
            if (FORBIDDEN_HEADERS.any { lower == it || (it.endsWith("-*") && lower.startsWith(it.dropLast(1))) }) continue
            if (lower.startsWith("proxy-")) continue
            val rawValue = obj.opt(rawName)
            if (rawValue == null || rawValue == JSONObject.NULL) continue
            val value = if (rawValue is String) rawValue
                else if (rawValue is Number || rawValue is Boolean) rawValue.toString() else return null
            if (value.length > MAX_HEADER_VALUE) return null
            if (value.any { it == '\r' || it == '\n' }) return null
            total += name.length + value.length
            if (total > MAX_HEADER_TOTAL) return null
            out.add(name to value)
        }
        return out
    }

    private fun parseBody(spec: JSONObject, method: String): ByteArray? {
        if (method == "GET" || method == "HEAD") return null
        val b64 = spec.optString("bodyB64")
        if (b64.isNotEmpty()) {
            if (b64.length > MAX_REQUEST_BYTES * 2) return TOO_LARGE
            val bytes = runCatching { Base64.getDecoder().decode(b64) }.getOrNull() ?: throw IllegalArgumentException("bad base64")
            if (bytes.size > MAX_REQUEST_BYTES) return TOO_LARGE
            return bytes
        }
        val text = spec.optString("body")
        val bytes = text.toByteArray(Charsets.UTF_8)
        if (bytes.size > MAX_REQUEST_BYTES) return TOO_LARGE
        return bytes
    }

    private fun isCleartextFailure(t: Throwable): Boolean {
        var current: Throwable? = t
        var depth = 0
        while (current != null && depth < 6) {
            if (current is UnknownServiceException) return true
            val message = current.message
            if (message != null && message.contains("cleartext", ignoreCase = true)) return true
            current = current.cause
            depth++
        }
        return false
    }

    private fun errorCategory(t: Throwable): String = when (t) {
        is java.net.SocketTimeoutException -> "timeout"
        is InterruptedIOException -> "timeout"
        is UnknownHostException, is ConnectException, is SSLException -> "network"
        else -> "network"
    }

    fun errorResult(category: String, requestUrl: String?, binary: Boolean = false): JSONObject {
        return JSONObject()
            .put("ok", false)
            .put("status", 0)
            .put("statusText", "")
            .put("headers", JSONObject())
            .put("body", "")
            .put("base64", binary)
            .put("url", requestUrl ?: "")
            .put("error", category)
    }

    private val TOO_LARGE = ByteArray(0)

    private val ALLOWED_METHODS = setOf("GET", "POST", "PUT", "DELETE", "HEAD", "OPTIONS", "PATCH")
    private val HEADER_NAME = Regex("^[!#$%&'*+.^_`|~0-9A-Za-z-]+$")
    private val FORBIDDEN_HEADERS = listOf(
        "host", "content-length", "connection", "upgrade", "transfer-encoding",
        "keep-alive", "te", "trailer", "proxy-connection", "proxy-authorization",
    )
}

// -----------------------------------------------------------------------------
// Synchronous crypto bridge (javax.crypto)
// -----------------------------------------------------------------------------

private object ExtCrypto {
    private const val MAX_INPUT = 1024 * 1024
    private const val MAX_RSA_INPUT = 16 * 1024

    fun handle(specJson: String): String {
        return try {
            val spec = JSONObject(specJson)
            when (spec.optString("op")) {
                "md5", "sha1", "sha256", "sha512" -> hash(spec)
                "aesEncrypt", "aesDecrypt" -> aes(spec)
                "rsaEncrypt" -> rsa(spec)
                "randomBytes" -> random(spec)
                else -> errorJson("unsupported")
            }
        } catch (t: Throwable) {
            errorJson(shortError(t, "crypto failed"))
        }
    }

    private fun hash(spec: JSONObject): String {
        val algorithm = when (spec.optString("op")) {
            "md5" -> "MD5"
            "sha1" -> "SHA-1"
            "sha256" -> "SHA-256"
            "sha512" -> "SHA-512"
            else -> return errorJson("unsupported")
        }
        val data = decodeBase64(spec.optString("dataB64"), MAX_INPUT) ?: return errorJson("too_large")
        val digest = MessageDigest.getInstance(algorithm).digest(data)
        val hex = digest.joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }
        return JSONObject().put("ok", true).put("hex", hex).toString()
    }

    private fun aes(spec: JSONObject): String {
        val encrypt = spec.optString("op") == "aesEncrypt"
        val mode = spec.optString("mode").lowercase(Locale.US)
        if (mode != "cbc" && mode != "ecb") return errorJson("unsupported_mode")
        val key = decodeBase64(spec.optString("keyB64"), 1024) ?: return errorJson("invalid_key")
        if (key.size != 16 && key.size != 24 && key.size != 32) return errorJson("invalid_key")
        val iv = if (mode == "cbc") {
            val decoded = decodeBase64(spec.optString("ivB64"), 1024) ?: return errorJson("invalid_iv")
            if (decoded.isEmpty()) ByteArray(16) else decoded
        } else null
        if (iv != null && iv.size != 16) return errorJson("invalid_iv")
        val data = decodeBase64(spec.optString("dataB64"), MAX_INPUT) ?: return errorJson("too_large")
        val padding = spec.optBoolean("padding", true)
        val transformation = "AES/" + mode.uppercase(Locale.US) + "/" + if (padding) "PKCS5Padding" else "NoPadding"
        val cipher = Cipher.getInstance(transformation)
        val keySpec = SecretKeySpec(key, "AES")
        if (iv != null) cipher.init(if (encrypt) Cipher.ENCRYPT_MODE else Cipher.DECRYPT_MODE, keySpec, IvParameterSpec(iv))
        else cipher.init(if (encrypt) Cipher.ENCRYPT_MODE else Cipher.DECRYPT_MODE, keySpec)
        val result = cipher.doFinal(data)
        return JSONObject().put("ok", true).put("dataB64", Base64.getEncoder().encodeToString(result)).toString()
    }

    private fun rsa(spec: JSONObject): String {
        val keyText = spec.optString("key")
        if (keyText.isEmpty() || keyText.length > 32768) return errorJson("invalid_key")
        val data = decodeBase64(spec.optString("dataB64"), MAX_RSA_INPUT) ?: return errorJson("too_large")
        val der = keyText
            .replace(Regex("-----BEGIN [^-]+-----"), "")
            .replace(Regex("-----END [^-]+-----"), "")
            .replace(Regex("\\s+"), "")
        val encoded = runCatching { Base64.getDecoder().decode(der) }.getOrNull() ?: return errorJson("invalid_key")
        val publicKey = runCatching {
            KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(encoded)) as RSAPublicKey
        }.getOrNull() ?: return errorJson("invalid_key")
        val padding = spec.optString("padding", "none")
        val transformation = if (padding == "pkcs1") "RSA/ECB/PKCS1Padding" else "RSA/ECB/NoPadding"
        val cipher = Cipher.getInstance(transformation)
        cipher.init(Cipher.ENCRYPT_MODE, publicKey)
        val input: ByteArray
        if (padding == "pkcs1") {
            input = data
        } else {
            val keySize = (publicKey.modulus.bitLength() + 7) / 8
            if (data.size > keySize) return errorJson("too_large")
            input = if (data.size == keySize) data else ByteArray(keySize - data.size) + data
        }
        val result = cipher.doFinal(input)
        return JSONObject().put("ok", true).put("dataB64", Base64.getEncoder().encodeToString(result)).toString()
    }

    private fun random(spec: JSONObject): String {
        val n = spec.optInt("n", -1)
        if (n < 0 || n > MAX_INPUT) return errorJson("invalid_size")
        val bytes = ByteArray(n)
        SecureRandom().nextBytes(bytes)
        return JSONObject().put("ok", true).put("b64", Base64.getEncoder().encodeToString(bytes)).toString()
    }

    private fun decodeBase64(text: String, limit: Int): ByteArray? {
        if (text.isEmpty()) return ByteArray(0)
        if (text.length > (limit * 4L) / 3L + 8L) return null
        val decoded = runCatching { Base64.getDecoder().decode(text) }.getOrNull() ?: return null
        return if (decoded.size > limit) null else decoded
    }

    private fun errorJson(message: String): String {
        return runCatching { JSONObject().put("ok", false).put("error", shortText(message)).toString() }
            .getOrDefault("{\"ok\":false,\"error\":\"crypto failed\"}")
    }
}

// -----------------------------------------------------------------------------
// Shared timer scheduler
// -----------------------------------------------------------------------------

private object ExtRuntimeTimers {
    private val scheduler: ScheduledThreadPoolExecutor by lazy {
        ScheduledThreadPoolExecutor(1, ThreadFactory { r -> Thread(r, "yinli-ext-timer").apply { isDaemon = true } }).apply {
            removeOnCancelPolicy = true
            executeExistingDelayedTasksAfterShutdownPolicy = false
        }
    }

    fun schedule(task: Runnable, delayMs: Long): ScheduledFuture<*>? {
        return try {
            scheduler.schedule(task, delayMs.coerceAtLeast(0L), TimeUnit.MILLISECONDS)
        } catch (t: Throwable) {
            null
        }
    }

}
