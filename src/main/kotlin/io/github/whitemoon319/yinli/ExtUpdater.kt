package io.github.whitemoon319.yinli

import android.content.Context
import android.os.Looper
import org.json.JSONObject
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.locks.ReentrantLock

/**
 * 扩展音源的自动/手动更新（音璃应用进程）。
 *
 * 更新只读取已记录的来源链接：直接导入的 `url` 与来自订阅清单的 `subscription`。
 * 本地文件/粘贴导入没有链接，不会自动更新（仍可重新导入覆盖）。
 *
 * 规则：
 * - 内容相同 → 保持脚本不变，只记录检查时间（UP_TO_DATE）。
 * - 内容不同且校验通过 → 原地更新，保留 id、启用状态、顺序与来源链接（UPDATED）。
 * - 只更新当前订阅（subscription == 清单 URL）绑定的条目；仅按该订阅内的
 *   精确 URL 或精确 ID 匹配，不按类型+名称兜底。新增时若 ID 已被本地或
 *   其他订阅占用，则跳过并保留原脚本，不改变其启用状态。
 * - 订阅清单里新增的项 → 添加（ADDED）；清单里不再列出的旧源不删除（SKIPPED 标注）。
 * - 抓取/校验失败 → 保留旧脚本，记录简短错误与检查时间（FAILED）。
 * - 手动与自动共用一把可重入锁；自动在每次 QQ 音乐冷启动（provider extHostStart）时
 *   触发一次（extOn、自动更新开关开启、存在带链接的源）；失败不抛出。
 * - 每次实际执行更新都会写入 `extUpdateAt`（手动/自动/单源）；有总时长与总流量预算。
 */
internal object ExtUpdater {
    enum class Status { UPDATED, UP_TO_DATE, FAILED, ADDED, SKIPPED }

    /** [sourceId] 对新添加/未匹配到旧源的失败项可能为空；[message] 为简短原因或结果。 */
    data class Result(
        val sourceId: String = "",
        val sourceName: String = "",
        val status: Status = Status.SKIPPED,
        val message: String = "",
    )

    // 6 个真实源顺序校验（每个 init 最长 8s）也需要余量；超出预算的剩余项标为跳过。
    private const val TOTAL_BUDGET_MS = 120_000L
    private const val TOTAL_BYTES_BUDGET = 24L * 1024 * 1024
    private const val MANUAL_LOCK_WAIT_MS = 45_000L

    private class UpdateException(message: String) : Exception(message)

    private class Budget(val deadline: Long) {
        var bytes = 0L
        fun allow(): Boolean = System.currentTimeMillis() < deadline && bytes < TOTAL_BYTES_BUDGET
    }

    private val gate = ReentrantLock()
    private val queued = AtomicBoolean(false)
    private val hostStarts = LinkedHashSet<String>()
    private val autoExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "YinliExtAutoUpdate").apply { isDaemon = true }
    }

    /** 未写入 `extAutoUpdate` 时视为开启。 */
    fun autoUpdateEnabled(options: JSONObject): Boolean =
        !options.has(ExtKeys.AUTO_UPDATE) || options.optBoolean(ExtKeys.AUTO_UPDATE, true)

    /**
     * 每次 QQ 音乐冷启动调用一次（provider extHostStart）。相同 token 只处理一次；
     * 自动检查在后台单线程执行，不阻塞宿主启动。
     */
    fun autoOnHostStart(ctx: Context, token: String?) {
        val key = token?.trim().orEmpty()
        if (key.isEmpty() || key.length > 128) return
        synchronized(hostStarts) {
            if (!hostStarts.add(key)) return
            while (hostStarts.size > 8) hostStarts.remove(hostStarts.first())
        }
        autoIfDue(ctx)
    }

    /**
     * 非阻塞入口：可在主线程 / Binder 线程调用。只有当前没有排队的自动检查时才入队；
     * 真正的网络与 JS 校验在后台单线程执行，并受更新锁保护。
     */
    private fun autoIfDue(ctx: Context) {
        if (!queued.compareAndSet(false, true)) return
        val app = ctx.applicationContext ?: ctx
        val accepted = runCatching {
            autoExecutor.execute {
                try {
                    autoCheck(app)
                } catch (t: Throwable) {
                    GlassLog.w("ext update auto ${t.javaClass.simpleName}")
                } finally {
                    queued.set(false)
                }
            }
        }.isSuccess
        if (!accepted) queued.set(false)
    }

    private fun autoCheck(app: Context) {
        if (!autoDue(app.options())) return
        if (!gate.tryLock()) return
        try {
            // 拿到锁后重新判断：可能刚完成一次手动/自动更新。
            if (!autoDue(app.options())) return
            val sources = ExtStore.sources(app)
            if (sources.none { it.url.isNotBlank() || it.subscription.isNotBlank() }) return
            GlassLog.i("ext update auto start sources=${sources.size}")
            // A provider call can wake a frozen app process before its DNS/network
            // is ready. Give it a moment, and retry once if every fetch failed for
            // a transient network reason.
            Thread.sleep(1200L)
            var results = runUpdate(app)
            if (results.isNotEmpty() && results.all { it.status == Status.FAILED } &&
                results.any { transientFailure(it.message) }) {
                Thread.sleep(3000L)
                if (autoDue(app.options())) results = runUpdate(app)
            }
            GlassLog.i("ext update auto done " + counts(results))
        } catch (t: Throwable) {
            GlassLog.w("ext update auto ${t.javaClass.simpleName}")
        } finally {
            gate.unlock()
        }
    }

    private fun autoDue(options: JSONObject): Boolean {
        if (!options.enabled(ExtKeys.ON)) return false
        if (!autoUpdateEnabled(options)) return false
        return true
    }

    private fun transientFailure(message: String): Boolean =
        message.contains("解析服务器") || message.contains("连接服务器") ||
            message.contains("超时") || message.contains("无法连接")

    /**
     * 手动全量更新（UI 后台线程调用）。与自动更新互斥；若自动更新正在进行，最多等待
     * 一段时间，超时返回一条 SKIPPED 结果而不是阻塞 UI 线程（调用方本身在后台线程）。
     */
    fun updateAll(ctx: Context, manual: Boolean): List<Result> {
        val app = ctx.applicationContext ?: ctx
        if (Looper.myLooper() == Looper.getMainLooper()) {
            return listOf(Result(status = Status.SKIPPED, message = "更新需要在后台线程执行"))
        }
        val locked = try {
            gate.tryLock(if (manual) MANUAL_LOCK_WAIT_MS else 0L, TimeUnit.MILLISECONDS)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            false
        }
        if (!locked) return listOf(Result(status = Status.SKIPPED, message = "正在检查更新，请稍候"))
        try {
            val results = runUpdate(app)
            GlassLog.i("ext update ${if (manual) "manual" else "auto"} " + counts(results))
            return results
        } catch (t: Throwable) {
            GlassLog.w("ext update ${t.javaClass.simpleName}")
            return listOf(Result(status = Status.FAILED, message = "更新失败：${ExtImport.explain(t)}".take(120)))
        } finally {
            gate.unlock()
        }
    }

    /** 单源更新（源详情“更新此源”）：仅使用该源的 url；不处理订阅清单。 */
    fun updateOne(ctx: Context, sourceId: String): List<Result> {
        val app = ctx.applicationContext ?: ctx
        if (Looper.myLooper() == Looper.getMainLooper()) {
            return listOf(Result(sourceId, "", Status.SKIPPED, "更新需要在后台线程执行"))
        }
        val locked = try {
            gate.tryLock(MANUAL_LOCK_WAIT_MS, TimeUnit.MILLISECONDS)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            false
        }
        if (!locked) return listOf(Result(sourceId, "", Status.SKIPPED, "正在检查更新，请稍候"))
        try {
            val source = ExtStore.sources(app).firstOrNull { it.id == sourceId }
                ?: return listOf(Result(sourceId, "", Status.FAILED, "未找到该音源"))
            if (source.url.isBlank()) {
                return listOf(
                    Result(
                        source.id, source.name, Status.SKIPPED,
                        if (source.subscription.isNotBlank()) "该音源来自订阅但缺少脚本链接" else "本地导入，无法自动更新",
                    ),
                )
            }
            try {
                val budget = Budget(System.currentTimeMillis() + TOTAL_BUDGET_MS)
                val result = updateDirect(app, source, budget)
                GlassLog.i("ext update one source=${source.id} status=${result.status}")
                return listOf(result)
            } finally {
                runCatching { markUpdateAt(app) }
            }
        } catch (t: Throwable) {
            GlassLog.w("ext update one ${t.javaClass.simpleName}")
            return listOf(Result(sourceId, "", Status.FAILED, "更新失败：${ExtImport.explain(t)}".take(120)))
        } finally {
            gate.unlock()
        }
    }

    // ---------- 更新主流程 ----------

    private fun runUpdate(app: Context): List<Result> {
        val started = System.currentTimeMillis()
        val budget = Budget(started + TOTAL_BUDGET_MS)
        val results = ArrayList<Result>()
        try {
            val snapshot = ExtStore.sources(app)
            // 1) 订阅清单：按清单 URL 去重（保持首次出现顺序）。
            val manifests = LinkedHashSet<String>()
            snapshot.forEach { if (it.subscription.isNotBlank()) manifests.add(it.subscription) }
            for (manifest in manifests) {
                val existing = snapshot.filter { it.subscription == manifest }
                if (!budget.allow()) {
                    existing.forEach { results.add(Result(it.id, it.name, Status.SKIPPED, "超出本次更新时间预算，未检查")) }
                    continue
                }
                results.addAll(updateManifest(app, manifest, existing, budget))
            }
            // 2) 其余直连源（subscription 为空且 url 非空）。
            val direct = snapshot.filter { it.subscription.isBlank() && it.url.isNotBlank() }
            for (source in direct) {
                val current = ExtStore.sources(app).firstOrNull { it.id == source.id }
                if (current == null) {
                    results.add(Result(source.id, source.name, Status.SKIPPED, "音源已不存在"))
                    continue
                }
                results.add(updateDirect(app, current, budget))
            }
            if (results.isEmpty()) {
                results.add(Result(status = Status.SKIPPED, message = "没有可更新的音源（仅带链接或订阅的源会更新）"))
            }
            return results
        } finally {
            runCatching { markUpdateAt(app) }
        }
    }

    /** 处理一个订阅清单：清单上的每一项都尝试更新/新增；旧源保留启用状态与顺序。 */
    private fun updateManifest(app: Context, manifestUrl: String, existing: List<ExtSource>, budget: Budget): List<Result> {
        val now = System.currentTimeMillis()
        val out = ArrayList<Result>()
        val text = try {
            if (!budget.allow()) {
                return existing.map { Result(it.id, it.name, Status.SKIPPED, "超出本次更新时间预算，未检查") }
            }
            fetchManifest(manifestUrl, budget)
        } catch (e: Exception) {
            val reason = "订阅清单：${reason(e)}".take(100)
            existing.forEach {
                runCatching { ExtStore.touch(app, it.id, now, reason.take(160)) }
                out.add(Result(it.id, it.name, Status.FAILED, reason))
            }
            if (existing.isEmpty()) out.add(Result("", "订阅", Status.FAILED, reason))
            return out
        }
        val entries = ExtImport.parseSubscription(text)
        if (entries == null || entries.isEmpty()) {
            val reason = if (entries == null) "订阅格式无法识别" else "订阅清单为空"
            existing.forEach {
                runCatching { ExtStore.touch(app, it.id, now, reason) }
                out.add(Result(it.id, it.name, Status.FAILED, reason))
            }
            if (existing.isEmpty()) out.add(Result("", "订阅", Status.FAILED, reason))
            return out
        }
        val truncated = entries.size > ExtImport.MAX_ENTRIES
        if (truncated) {
            out.add(Result("", "订阅", Status.SKIPPED, "共 ${entries.size} 项，仅检查前 ${ExtImport.MAX_ENTRIES} 项"))
        }
        val listed = HashSet<String>()
        val seen = HashSet<String>()
        for (entry in entries.take(ExtImport.MAX_ENTRIES)) {
            val resolved = ExtImport.absoluteUrl(entry.url, manifestUrl)
            if (resolved == null) {
                out.add(Result("", entry.label, Status.FAILED, if (entry.url.isBlank()) "缺少脚本链接" else "链接无效，仅支持 HTTPS"))
                continue
            }
            if (!seen.add(resolved)) continue // 同一清单内的重复链接只处理一次
            val current = ExtStore.sources(app)
            // Failure reporting may use only an entry already bound to this
            // manifest. Never attribute a failure to a local script sharing a URL.
            val byUrl = current.firstOrNull { it.subscription == manifestUrl && it.url == resolved }
            if (!budget.allow()) {
                if (byUrl != null) {
                    listed.add(byUrl.id)
                    out.add(Result(byUrl.id, byUrl.name, Status.SKIPPED, "超出本次更新时间预算，未检查"))
                } else {
                    out.add(Result("", entry.label, Status.SKIPPED, "超出本次更新时间预算，未检查"))
                }
                continue
            }
            val script = try {
                fetchScript(resolved, budget)
            } catch (e: Exception) {
                val reason = reason(e).take(100)
                if (byUrl != null) {
                    listed.add(byUrl.id)
                    runCatching { ExtStore.touch(app, byUrl.id, now, reason.take(160)) }
                    out.add(Result(byUrl.id, byUrl.name, Status.FAILED, reason))
                } else {
                    out.add(Result("", entry.label, Status.FAILED, reason))
                }
                continue
            }
            val inspected = try {
                ExtRuntimeApi.inspect(script)
            } catch (e: Exception) {
                ExtInspect(null, null, "校验失败：${ExtImport.explain(e)}")
            }
            val kind = inspected.kind
            val meta = inspected.meta
            if (!inspected.ok || kind == null || meta == null || meta.name.isBlank()) {
                val reason = shortError(inspected.error).ifBlank { "无法识别的脚本" }.take(100)
                if (byUrl != null) {
                    listed.add(byUrl.id)
                    runCatching { ExtStore.touch(app, byUrl.id, now, reason.take(160)) }
                    out.add(Result(byUrl.id, byUrl.name, Status.FAILED, reason))
                } else {
                    out.add(Result("", entry.label, Status.FAILED, reason))
                }
                continue
            }
            val resolution = ExtUpdateRules.resolve(current, manifestUrl, resolved, kind, meta)
            if (resolution is ExtUpdateResolution.Conflict) {
                listed.addAll(resolution.keepIds)
                resolution.keepIds.forEach { id ->
                    current.firstOrNull { it.id == id }?.let { kept ->
                        runCatching { ExtStore.touch(app, kept.id, now, resolution.reason.take(160)) }
                    }
                }
                val kept = resolution.keepIds.firstOrNull()?.let { id -> current.firstOrNull { it.id == id } }
                out.add(
                    Result(
                        kept?.id.orEmpty(),
                        kept?.name ?: entry.label,
                        Status.SKIPPED,
                        resolution.reason,
                    ),
                )
                continue
            }
            if (resolution is ExtUpdateResolution.Existing) {
                val target = resolution.source
                listed.add(target.id)
                val old = ExtStore.read(app, target)
                if (old == script) {
                    runCatching { ExtStore.touch(app, target.id, now) }
                    out.add(Result(target.id, target.name, Status.UP_TO_DATE, "已是最新版本${versionSuffix(meta.version)}"))
                    continue
                }
                val attempt = runCatching { ExtStore.update(app, target.id, kind, meta, script) }
                val updated = attempt.getOrNull()
                if (updated == null) {
                    val reason = attempt.exceptionOrNull()?.let { ExtImport.explain(it) }?.take(80) ?: "无法更新音源脚本"
                    runCatching { ExtStore.touch(app, target.id, now, reason.take(160)) }
                    out.add(Result(target.id, target.name, Status.FAILED, reason))
                } else {
                    out.add(Result(updated.id, updated.name, Status.UPDATED, "已更新${versionSuffix(updated.version)}"))
                }
            } else {
                // Defense in depth: even if ownership changed between resolve
                // and install, a subscription must not replace an existing id.
                val attempt = runCatching {
                    ExtStore.install(
                        app, kind, meta, script, url = resolved, subscription = manifestUrl,
                        allowReplace = false,
                    )
                }
                val added = attempt.getOrNull()
                if (added == null) {
                    val reason = attempt.exceptionOrNull()?.let { ExtImport.explain(it) }?.take(80) ?: "无法添加音源"
                    out.add(Result("", meta.name.take(40), Status.FAILED, reason))
                } else {
                    listed.add(added.id)
                    runCatching { ExtStore.touch(app, added.id, now) }
                    out.add(Result(added.id, added.name, Status.ADDED, "已添加${versionSuffix(added.version)}"))
                }
            }
        }
        // 清单里不再列出的旧源：保留，不自动删除。
        for (old in existing) {
            if (old.id !in listed) {
                out.add(Result(old.id, old.name, Status.SKIPPED, if (truncated) "未检查或未列出，已保留" else "订阅中未列出，已保留"))
            }
        }
        return out
    }

    /** 更新一个直连源：抓取 → 校验 → 比较内容 → 原地更新或记录“已是最新”。 */
    private fun updateDirect(app: Context, source: ExtSource, budget: Budget): Result {
        val now = System.currentTimeMillis()
        if (source.url.isBlank()) return Result(source.id, source.name, Status.SKIPPED, "没有更新链接")
        if (!budget.allow()) return Result(source.id, source.name, Status.SKIPPED, "超出本次更新时间预算，未检查")
        val script = try {
            fetchScript(source.url, budget)
        } catch (e: Exception) {
            val reason = reason(e).take(100)
            runCatching { ExtStore.touch(app, source.id, now, reason.take(160)) }
            return Result(source.id, source.name, Status.FAILED, reason)
        }
        val inspected = try {
            ExtRuntimeApi.inspect(script)
        } catch (e: Exception) {
            ExtInspect(null, null, "校验失败：${ExtImport.explain(e)}")
        }
        val kind = inspected.kind
        val meta = inspected.meta
        if (!inspected.ok || kind == null || meta == null || meta.name.isBlank()) {
            val reason = shortError(inspected.error).ifBlank { "无法识别的脚本" }.take(100)
            runCatching { ExtStore.touch(app, source.id, now, reason.take(160)) }
            return Result(source.id, source.name, Status.FAILED, reason)
        }
        if (kind != source.kind) {
            val reason = "脚本类型已变化（${source.kind.label} → ${kind.label}），未更新"
            runCatching { ExtStore.touch(app, source.id, now, reason.take(160)) }
            return Result(source.id, source.name, Status.FAILED, reason)
        }
        val old = ExtStore.read(app, source)
        if (old == script) {
            runCatching { ExtStore.touch(app, source.id, now) }
            return Result(source.id, source.name, Status.UP_TO_DATE, "已是最新版本${versionSuffix(meta.version)}")
        }
        val attempt = runCatching { ExtStore.update(app, source.id, kind, meta, script) }
        val updated = attempt.getOrNull()
        if (updated == null) {
            val reason = attempt.exceptionOrNull()?.let { ExtImport.explain(it) }?.take(80) ?: "无法更新音源脚本"
            runCatching { ExtStore.touch(app, source.id, now, reason.take(160)) }
            return Result(source.id, source.name, Status.FAILED, reason)
        }
        return Result(updated.id, updated.name, Status.UPDATED, "已更新${versionSuffix(updated.version)}")
    }

    // ---------- 抓取 ----------

    private fun fetchScript(url: String, budget: Budget): String {
        val fetched = ExtImport.fetch(url, ExtImport.SCRIPT_BODY_LIMIT, ExtImport.ACCEPT_SCRIPT)
        budget.bytes += fetched.bytes.size
        if (fetched.bytes.size > ExtKeys.MAX_SCRIPT_BYTES) throw UpdateException("脚本超过 1 MiB")
        val script = ExtImport.decode(fetched.bytes, ExtImport.SCRIPT_BODY_LIMIT)
        if (ExtImport.looksJson(script)) throw UpdateException("链接指向订阅而非脚本")
        return script
    }

    private fun fetchManifest(url: String, budget: Budget): String {
        val fetched = ExtImport.fetch(url, ExtImport.SUBSCRIPTION_BODY_LIMIT, ExtImport.ACCEPT_SUBSCRIPTION)
        budget.bytes += fetched.bytes.size
        val text = ExtImport.decode(fetched.bytes, ExtImport.SUBSCRIPTION_BODY_LIMIT)
        if (!fetched.isJson && !ExtImport.looksJson(text)) throw UpdateException("链接返回的不是订阅 JSON")
        return text
    }

    // ---------- 辅助 ----------

    private fun markUpdateAt(app: Context) {
        val options = app.options()
        options.put(ExtKeys.UPDATE_AT, System.currentTimeMillis())
        app.commitOptions(options)
    }

    private fun reason(error: Throwable): String = when (error) {
        is UpdateException -> error.message.orEmpty()
        else -> ExtImport.explain(error)
    }

    private fun shortError(raw: String): String = raw.lineSequence().firstOrNull()?.trim().orEmpty().take(100)

    private fun versionSuffix(version: String): String {
        val v = version.trim().take(20)
        return if (v.isEmpty()) "" else "（$v）"
    }

    private fun counts(results: List<Result>): String =
        "updated=${results.count { it.status == Status.UPDATED }} added=${results.count { it.status == Status.ADDED }}" +
            " upToDate=${results.count { it.status == Status.UP_TO_DATE }} failed=${results.count { it.status == Status.FAILED }}" +
            " skipped=${results.count { it.status == Status.SKIPPED }}"

    /** 一行摘要，用于 toast / 弹窗标题（不含任何 URL）。 */
    fun summary(results: List<Result>): String {
        if (results.isEmpty()) return "没有可更新的音源"
        val updated = results.count { it.status == Status.UPDATED }
        val added = results.count { it.status == Status.ADDED }
        val upToDate = results.count { it.status == Status.UP_TO_DATE }
        val failed = results.count { it.status == Status.FAILED }
        val skipped = results.count { it.status == Status.SKIPPED }
        if (updated + added + upToDate + failed == 0) {
            return results.first().message.ifBlank { "没有可更新的音源" }
        }
        val parts = ArrayList<String>(5)
        if (updated > 0) parts.add("已更新 $updated")
        if (added > 0) parts.add("已添加 $added")
        if (upToDate > 0) parts.add("已是最新 $upToDate")
        if (failed > 0) parts.add("失败 $failed")
        if (skipped > 0) parts.add("跳过 $skipped")
        return "检查完成：" + parts.joinToString("、")
    }

    /** 结果列表中的一行（简短、不含 URL）。 */
    fun line(result: Result): String {
        val icon = when (result.status) {
            Status.UPDATED -> "↑"
            Status.UP_TO_DATE -> "✓"
            Status.FAILED -> "✕"
            Status.ADDED -> "＋"
            Status.SKIPPED -> "–"
        }
        val name = result.sourceName.ifBlank { "音源" }
        val detail = result.message.ifBlank {
            when (result.status) {
                Status.UPDATED -> "已更新"
                Status.UP_TO_DATE -> "已是最新版本"
                Status.FAILED -> "失败"
                Status.ADDED -> "已添加"
                Status.SKIPPED -> "已跳过"
            }
        }
        return "$icon $name · $detail"
    }
}
