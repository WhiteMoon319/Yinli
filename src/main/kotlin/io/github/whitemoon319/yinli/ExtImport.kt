package io.github.whitemoon319.yinli

import android.content.Context
import android.os.Looper
import okhttp3.CookieJar
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.URI
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.util.concurrent.TimeUnit

/**
 * 扩展音源的导入管线（音璃应用进程）。
 *
 * 三个入口共用同一条校验路径：
 * - [importFile] / [importText]：本地字节或粘贴文本；内容为订阅 JSON 时按订阅处理。
 * - [importUrl]：抓取单脚本或订阅。订阅逐项抓取、逐项校验，单项失败不中断其余项。
 *
 * 脚本只会在 [ExtRuntimeApi.inspect]（QuickJS 沙箱）通过后交给 [ExtStore.install]；
 * 校验失败不落盘、不写元数据。脚本/订阅下载只允许 HTTPS，手动限制重定向次数，
 * 连接 10s / 读取 15s，脚本与订阅分别有大小上限，一次订阅还有总大小预算。
 *
 * 网络与 QuickJS 会阻塞，调用方必须在后台线程执行（例如 SettingsActivity.work）。
 */
internal object ExtImport {
    /** 一次导入的结果。failed 只统计真正尝试后失败的项；重复项与超出上限的项放在 message 里。 */
    data class Result(
        val added: Int = 0,
        val updated: Int = 0,
        val failed: Int = 0,
        val message: String = "",
    ) {
        val ok: Boolean get() = added + updated > 0
    }

    /** 本地文件/粘贴文本的读取上限（含订阅 JSON）。 */
    const val LOCAL_FILE_LIMIT = 2 * 1024 * 1024

    private const val SCRIPT_BYTES = ExtKeys.MAX_SCRIPT_BYTES // 1 MiB
    // 更新器（ExtUpdater）复用同一套抓取/解析/校验限制。
    internal const val SCRIPT_BODY_LIMIT = 1536 * 1024 // 1.5 MiB：允许略超再按 1 MiB 拒绝
    internal const val SUBSCRIPTION_BODY_LIMIT = 2 * 1024 * 1024
    internal const val MAX_ENTRIES = 30
    private const val MAX_REDIRECTS = 5
    private const val MAX_TOTAL_BYTES = 10L * 1024 * 1024 // 一次订阅抓取的总大小预算
    internal const val MAX_URL_LENGTH = 2048
    private const val UA = "Yinli/Android extension-source-import"
    internal const val ACCEPT_SUBSCRIPTION = "application/json, text/javascript, application/javascript, text/plain, */*;q=0.5"
    internal const val ACCEPT_SCRIPT = "application/javascript, text/javascript, text/plain, */*;q=0.5"
    private val REDIRECTS = setOf(301, 302, 303, 307, 308)

    private class ImportException(message: String) : Exception(message)

    private val http: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .cookieJar(CookieJar.NO_COOKIES)
            .followRedirects(false)
            .followSslRedirects(false)
            .retryOnConnectionFailure(false)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .callTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    /** 本地文件（字节）。内容可以是单个脚本，也可以是订阅 JSON。 */
    fun importFile(ctx: Context, bytes: ByteArray): Result {
        offMain()
        if (bytes.isEmpty()) return failure("文件为空")
        if (bytes.size > LOCAL_FILE_LIMIT) return failure("文件超过 2 MiB")
        val text = try {
            decode(bytes, LOCAL_FILE_LIMIT)
        } catch (e: Exception) {
            return failure(e)
        }
        return if (looksJson(text)) fromSubscription(ctx, text, null, bytes.size) else single(ctx, text)
    }

    /** 粘贴的文本。内容可以是单个脚本，也可以是订阅 JSON。 */
    fun importText(ctx: Context, text: String): Result {
        offMain()
        if (text.toByteArray(Charsets.UTF_8).size > LOCAL_FILE_LIMIT) return failure("文本超过 2 MiB")
        val clean = try {
            validate(text.removePrefix("\uFEFF"))
        } catch (e: Exception) {
            return failure(e)
        }
        return if (looksJson(clean)) fromSubscription(ctx, clean, null, clean.toByteArray().size) else single(ctx, clean)
    }

    /** 链接：单脚本，或 MusicFree / LX 订阅 JSON（逐项抓取）。 */
    fun importUrl(ctx: Context, rawUrl: String): Result {
        offMain()
        val url = absoluteUrl(rawUrl, null) ?: return failure("链接无效，仅支持 HTTPS")
        val fetched = try {
            fetch(url, SUBSCRIPTION_BODY_LIMIT, ACCEPT_SUBSCRIPTION)
        } catch (e: Exception) {
            return failure(e)
        }
        val text = try {
            decode(fetched.bytes, SUBSCRIPTION_BODY_LIMIT)
        } catch (e: Exception) {
            return failure(e)
        }
        if (!fetched.isJson && !looksJson(text) && fetched.contentType.contains("text/html", ignoreCase = true)) {
            return failure("链接返回的是网页，请使用原始脚本或订阅地址")
        }
        return if (fetched.isJson || looksJson(text)) fromSubscription(ctx, text, fetched.url, fetched.bytes.size) else single(ctx, text, fetched.url)
    }

    /** 把异常翻译成可展示的短句（不含堆栈）。 */
    fun explain(error: Throwable): String {
        val message = error.message.orEmpty()
        return when {
            error is ImportException -> message
            error is java.net.UnknownHostException -> "无法解析服务器地址"
            error is java.net.SocketTimeoutException -> "连接超时"
            error is java.io.InterruptedIOException -> "请求超时"
            error is java.net.ConnectException -> "无法连接服务器"
            error is javax.net.ssl.SSLException -> "安全连接失败"
            error is java.io.IOException -> when {
                "CLEARTEXT" in message -> "当前不允许明文 HTTP，请改用 HTTPS 链接"
                "timeout" in message.lowercase() -> "连接超时"
                message.isNotBlank() -> message.take(80)
                else -> "网络错误"
            }
            message.isNotBlank() -> message.take(80)
            else -> "操作失败（${error.javaClass.simpleName}）"
        }
    }

    fun failure(reason: String): Result = Result(failed = 1, message = "导入失败：${reason.take(160)}")

    fun failure(error: Throwable): Result = failure(explain(error))

    private fun offMain() {
        check(Looper.myLooper() != Looper.getMainLooper()) { "导入需要在后台线程执行" }
    }

    // ---------- 单脚本 ----------

    private fun single(ctx: Context, script: String, url: String = ""): Result {
        if (script.isBlank()) return failure("内容为空")
        if (script.toByteArray(Charsets.UTF_8).size > SCRIPT_BYTES) return failure("脚本超过 1 MiB")
        val inspect = try {
            ExtRuntimeApi.inspect(script)
        } catch (e: Exception) {
            return failure("校验失败：${explain(e)}")
        }
        val kind = inspect.kind
        val meta = inspect.meta
        if (!inspect.ok || kind == null || meta == null) {
            return failure(shortError(inspect.error).ifBlank { "无法识别为 LX Music 或 MusicFree 脚本" })
        }
        if (meta.name.isBlank()) return failure("脚本未提供名称")
        val id = extSourceId(kind, meta.name, meta.author)
        val existing = ExtStore.sources(ctx)
        val existed = existing.any { it.id == id }
        if (!existed && existing.size >= ExtKeys.MAX_SOURCES) return failure("最多添加 ${ExtKeys.MAX_SOURCES} 个音源")
        val source = try {
            ExtStore.install(ctx, kind, meta, script, url = url)
        } catch (e: Exception) {
            return failure(explain(e))
        }
        GlassLog.i("ext import kind=${kind.id} updated=$existed size=${source.size}")
        val label = "「${source.name}」· ${kind.label}" + source.version.trim().takeIf { it.isNotEmpty() }?.let { " ${it.take(20)}" }.orEmpty()
        return if (existed) Result(updated = 1, message = "已更新$label") else Result(added = 1, message = "已添加$label")
    }

    // ---------- 订阅 ----------

    internal data class Entry(val label: String, val url: String)

    /** 解析 MusicFree `{plugins:[...]}` 与 LX `[...]` / `{sources:[...]}` / `{data:[...]}`。 */
    internal fun parseSubscription(text: String): List<Entry>? {
        val trimmed = text.trim()
        val array: JSONArray = when {
            trimmed.startsWith("[") -> runCatching { JSONArray(trimmed) }.getOrNull() ?: return null
            trimmed.startsWith("{") -> {
                val obj = runCatching { JSONObject(trimmed) }.getOrNull() ?: return null
                obj.optJSONArray("plugins") ?: obj.optJSONArray("sources") ?: obj.optJSONArray("data") ?: return null
            }
            else -> return null
        }
        val out = ArrayList<Entry>(array.length())
        for (i in 0 until array.length()) {
            val raw = array.opt(i)
            if (raw is String) { // 少数列表直接写脚本地址
                out.add(Entry("第 ${i + 1} 项", raw.trim()))
                continue
            }
            val item = raw as? JSONObject ?: continue
            val name = item.field("name").take(40)
            val url = listOf("url", "src", "link").firstNotNullOfOrNull { key ->
                item.field(key).takeIf { it.isNotEmpty() }
            }.orEmpty()
            out.add(Entry(name.ifBlank { "第 ${i + 1} 项" }, url))
        }
        return out
    }

    private fun JSONObject.field(name: String): String = if (isNull(name)) "" else optString(name).trim()

    private fun fromSubscription(ctx: Context, text: String, baseUrl: String?, initialBytes: Int): Result {
        val all = parseSubscription(text) ?: return failure("订阅格式无法识别")
        if (all.isEmpty()) return failure("订阅中没有可导入的音源")
        val subscription = baseUrl.orEmpty()
        val batch = Batch()
        val notes = ArrayList<String>()
        if (all.size > MAX_ENTRIES) notes.add("订阅共 ${all.size} 项，仅处理前 $MAX_ENTRIES 项")
        val entries = all.take(MAX_ENTRIES)
        val seen = HashSet<String>()
        var total = initialBytes.toLong()
        for ((index, entry) in entries.withIndex()) {
            val resolved = absoluteUrl(entry.url, baseUrl)
            if (resolved == null) {
                batch.fail(entry.label, if (entry.url.isBlank()) "缺少脚本链接" else "链接无效，仅支持 HTTPS")
                continue
            }
            if (!seen.add(resolved)) continue // 同一订阅内的重复链接只处理一次
            if (total >= MAX_TOTAL_BYTES) {
                notes.add("已达总大小上限，${entries.size - index} 项未处理")
                break
            }
            try {
                val fetched = fetch(resolved, SCRIPT_BODY_LIMIT, ACCEPT_SCRIPT)
                total += fetched.bytes.size
                if (fetched.bytes.size > SCRIPT_BYTES) throw ImportException("脚本超过 1 MiB")
                val script = decode(fetched.bytes, SCRIPT_BODY_LIMIT)
                if (looksJson(script)) throw ImportException("链接指向订阅而非脚本")
                installScript(ctx, script, batch, resolved, subscription)
            } catch (e: Exception) {
                batch.fail(entry.label, explain(e))
            }
        }
        GlassLog.i("ext import batch entries=${entries.size} added=${batch.added} updated=${batch.updated} failed=${batch.failed}")
        return batch.result(notes)
    }

    private fun installScript(ctx: Context, script: String, batch: Batch, url: String, subscription: String) {
        if (script.isBlank()) throw ImportException("内容为空")
        if (script.toByteArray(Charsets.UTF_8).size > SCRIPT_BYTES) throw ImportException("脚本超过 1 MiB")
        val inspect = try {
            ExtRuntimeApi.inspect(script)
        } catch (e: Exception) {
            throw ImportException("校验失败：${explain(e)}")
        }
        val kind = inspect.kind
        val meta = inspect.meta
        if (!inspect.ok || kind == null || meta == null) {
            throw ImportException(shortError(inspect.error).ifBlank { "无法识别为 LX Music 或 MusicFree 脚本" })
        }
        if (meta.name.isBlank()) throw ImportException("脚本未提供名称")
        val id = extSourceId(kind, meta.name, meta.author)
        if (id in batch.ids) return // 名称/作者相同的重复条目只保留首个
        val existing = ExtStore.sources(ctx)
        val existed = existing.any { it.id == id }
        if (!existed && existing.size >= ExtKeys.MAX_SOURCES) throw ImportException("最多添加 ${ExtKeys.MAX_SOURCES} 个音源")
        ExtStore.install(ctx, kind, meta, script, url = url, subscription = subscription, batch = true)
        batch.ids.add(id)
        if (existed) batch.updated++ else batch.added++
    }

    private class Batch {
        var added = 0
        var updated = 0
        var failed = 0
        val details = ArrayList<Pair<String, String>>()
        val ids = HashSet<String>()

        fun fail(label: String, reason: String) {
            failed++
            if (details.size < 8) details.add(label.take(40) to reason.take(100))
        }

        fun result(notes: List<String>): Result {
            val ok = added + updated
            val message = buildString {
                when {
                    ok > 0 -> {
                        append("已导入 $ok 个")
                        if (added > 0 && updated > 0) append("（新增 $added、更新 $updated）")
                        else if (updated > 0) append("（更新）")
                        if (failed > 0) append("，$failed 个失败")
                    }
                    failed > 0 -> append("导入失败")
                    else -> append("没有可导入的音源")
                }
                val first = details.firstOrNull()
                if (failed > 0 && first != null) {
                    append("：").append(first.first).append(" ").append(first.second)
                    if (failed > 1) append(" 等")
                }
                for (note in notes) {
                    if (note.isNotBlank()) {
                        if (isNotEmpty()) append("；")
                        append(note)
                    }
                }
            }
            return Result(added, updated, failed, message.take(280))
        }
    }

    // ---------- 网络 ----------

    internal class Fetched(val bytes: ByteArray, val url: String, val contentType: String) {
        val isJson: Boolean get() = contentType.contains("json", ignoreCase = true)
    }

    internal fun fetch(rawUrl: String, limit: Int, accept: String): Fetched {
        var current = rawUrl
        var hops = 0
        while (true) {
            val uri = runCatching { URI(current) }.getOrNull() ?: throw ImportException("链接无效")
            val scheme = uri.scheme?.lowercase()
            if (scheme != "https") throw ImportException("脚本与订阅下载仅支持 HTTPS 链接")
            val host = uri.host ?: throw ImportException("链接缺少主机名")
            val request = Request.Builder()
                .url(current)
                .header("User-Agent", UA)
                .header("Accept", accept)
                .header("Accept-Language", "zh-CN,zh;q=0.8,en;q=0.6")
                .get()
                .build()
            val next: String? = http.newCall(request).execute().use { response ->
                if (response.code in REDIRECTS) {
                    if (hops >= MAX_REDIRECTS) throw ImportException("重定向次数过多")
                    val location = response.header("Location") ?: throw ImportException("重定向缺少目标地址")
                    return@use absoluteUrl(location, current) ?: throw ImportException("重定向地址无效，仅支持 HTTPS")
                }
                if (response.code !in 200..299) throw ImportException("服务器返回 HTTP ${response.code}")
                val bytes = readLimited(response, limit)
                return Fetched(bytes, current, response.header("Content-Type").orEmpty())
            }
            current = next ?: throw ImportException("重定向失败")
            hops++
        }
    }

    private fun readLimited(response: Response, limit: Int): ByteArray {
        val body = response.body ?: return ByteArray(0)
        if (body.contentLength() > limit) throw ImportException("响应内容超过 ${limit / 1024} KiB")
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        body.byteStream().use { input ->
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                if (n == 0) continue
                if (out.size() + n > limit) throw ImportException("响应内容超过 ${limit / 1024} KiB")
                out.write(buffer, 0, n)
            }
        }
        return out.toByteArray()
    }

    /** 只接受 HTTPS 绝对链接；[base] 非空时按 RFC 3986 解析相对地址。 */
    internal fun absoluteUrl(raw: String, base: String? = null): String? {
        val text = raw.trim()
        if (text.isEmpty() || text.length > MAX_URL_LENGTH) return null
        if (text.any { it == '\u0000' || it == '\n' || it == '\r' || it == '\t' || it == ' ' }) return null
        val uri = runCatching { if (base == null) URI(text) else URI(base).resolve(text) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase()
        if (scheme != "https") return null
        if (uri.host.isNullOrBlank()) return null
        // 与 ExtModel.safeUrl 的更新元数据规则一致：不保存凭据与片段。
        if (uri.rawUserInfo != null || uri.rawFragment != null) return null
        return uri.toASCIIString()
    }

    // ---------- 文本 ----------

    internal fun looksJson(text: String): Boolean {
        val first = text.firstOrNull { !it.isWhitespace() } ?: return false
        return first == '{' || first == '['
    }

    internal fun decode(bytes: ByteArray, limit: Int): String {
        if (bytes.isEmpty()) throw ImportException("内容为空")
        if (bytes.size > limit) throw ImportException("内容超过 ${limit / 1024} KiB")
        val decoder = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        val text = try {
            decoder.decode(ByteBuffer.wrap(bytes)).toString()
        } catch (_: CharacterCodingException) {
            throw ImportException("仅支持 UTF-8 文本")
        }
        return validate(text.removePrefix("\uFEFF"))
    }

    private fun validate(text: String): String {
        if (text.isBlank()) throw ImportException("内容为空")
        if (text.indexOf('\u0000') >= 0) throw ImportException("内容不是脚本文本（包含二进制数据）")
        var control = 0
        for (ch in text) if (ch < ' ' && ch != '\n' && ch != '\r' && ch != '\t') control++
        if (control > 16 && control * 50 > text.length) throw ImportException("内容不是脚本文本（包含二进制数据）")
        return text
    }

    private fun shortError(raw: String): String =
        raw.lineSequence().firstOrNull()?.trim().orEmpty().take(120)
}
