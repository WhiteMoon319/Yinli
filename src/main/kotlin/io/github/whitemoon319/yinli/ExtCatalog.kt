package io.github.whitemoon319.yinli

import android.content.Context
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutionException
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.ThreadFactory
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import java.util.concurrent.locks.ReentrantLock

/**
 * 扩展音源的并发编排：配置快照、适配器生命周期、健康度、搜索/取址缓存、单飞与首响应。
 *
 * 线程模型：
 * - [workers] 按最大源数配置线程，一次搜索轮次里每个源一个任务；任务内部顺序做 search → resolve → probe。
 * - 适配器按 (source.id, updatedAt, size) 缓存；同一适配器的调用经 [AdapterSlot.lock] 串行
 *   （runtime 自身也有锁，这里只保证等待受 deadline 约束）。
 * - 每次 configure 都替换配置快照；只有 extSources/extRev/fingerprint 变化时才递增世代、
 *   清缓存并让适配器按来源的 updatedAt/size 变化重新打开。
 * - [cancel] 只递增世代，不关闭引擎；旧轮次在下一个检查点（≤50ms 轮询）退出并忽略迟到结果。
 * - 缓存、健康度、单飞各自有锁；适配器初始化在源级锁内执行，不持全局缓存/健康度锁。
 *
 * 不记录查询词/URL/headers/脚本内容；不调用 ExtStore 的写方法（QQ 进程不可写）。
 */
internal object ExtCatalog {
    private const val SEARCH_TIMEOUT_MS = 6_000L
    // Manual picks may wait for a real LX source to fall back across several
    // upstream providers. The caller's deadline still caps this (auto rounds
    // keep their own total budget), so only the per-attempt cap is raised.
    private const val RESOLVE_TIMEOUT_MS = 25_000L
    private const val PROBE_TIMEOUT_MS = 6_000L
    private const val SEARCH_LIMIT = 20
    private const val TOP_CANDIDATES = 2
    private const val SOURCE_PANEL_LIMIT = 8
    private const val POOL_SIZE = ExtKeys.MAX_SOURCES

    private const val SEARCH_TTL_MS = 5 * 60_000L
    private const val RESOLVE_TTL_MS = 4 * 60_000L
    private const val NEGATIVE_TTL_MS = 15_000L
    private const val SEARCH_CACHE_MAX = 96
    private const val RESOLVE_CACHE_MAX = 128

    private const val FAILURES_BEFORE_COOLDOWN = 2
    private const val COOLDOWN_BASE_MS = 60_000L
    private const val COOLDOWN_MAX_MS = 600_000L

    private const val STATUS_DELAY_MS = 450L
    private const val INITIAL_FINGERPRINT = "\u0000"

    private val NO_SOURCES = "扩展音源未开启或没有可用音源"
    private val CANCELLED = "音源搜索已取消"

    private fun daemonFactory(prefix: String) = ThreadFactory { runnable ->
        Thread(runnable, prefix).apply { isDaemon = true }
    }

    private val workers: ExecutorService = ThreadPoolExecutor(
        POOL_SIZE, POOL_SIZE, 30L, TimeUnit.SECONDS, LinkedBlockingQueue(), daemonFactory("YinliExt"),
    ).apply { allowCoreThreadTimeOut(true) }

    private val syncExecutor: ExecutorService =
        Executors.newSingleThreadExecutor(daemonFactory("YinliExtSync"))
    private val syncSeq = AtomicLong(0L)
    private val syncPending = AtomicInteger(0)

    /**
     * QQ 进程：脚本同步交给单线程执行器，不阻塞 configure 调用方。只执行最新一次排队，
     * 被更新配置覆盖的旧任务跳过；pending 计数供 readScript 在刚配置完时短暂等待。
     */
    private fun scheduleSync(ctx: Context, config: JSONObject) {
        val seq = syncSeq.incrementAndGet()
        val snapshot = runCatching { JSONObject(config.toString()) }.getOrNull() ?: return
        syncPending.incrementAndGet()
        try {
            syncExecutor.execute {
                try {
                    if (seq == syncSeq.get()) {
                        val list = try {
                            ExtStore.sync(ctx, snapshot)
                        } catch (t: Throwable) {
                            GlassLog.w("ext sync ${t.javaClass.simpleName}")
                            null
                        }
                        if (list != null) GlassLog.i("ext sync count=${list.size}")
                    }
                } finally {
                    syncPending.decrementAndGet()
                }
            }
        } catch (t: Throwable) {
            syncPending.decrementAndGet()
            GlassLog.w("ext sync submit ${t.javaClass.simpleName}")
        }
    }

    private val statusTimer = ScheduledThreadPoolExecutor(1, daemonFactory("YinliExtTimer")).apply {
        removeOnCancelPolicy = true
        executeExistingDelayedTasksAfterShutdownPolicy = false
    }

    // ── 配置快照 ────────────────────────────────────────────────────────────────

    private val stateLock = Any()
    @Volatile private var appContext: Context? = null
    @Volatile private var snapshotSources: List<ExtSource> = emptyList()
    @Volatile private var snapshotConfig: JSONObject? = null
    @Volatile private var snapshotOn: Boolean = true
    private var snapshotFingerprint: String = INITIAL_FINGERPRINT
    private var snapshotRev: Long = -1L

    /** 进程内取消世代：cancel() 递增；所有旧任务在检查点失效。 */
    private val generation = AtomicLong(0L)

    fun configure(ctx: Context, config: JSONObject) {
        applyConfig(ctx.applicationContext ?: ctx, config)
    }

    private fun applyConfig(ctx: Context?, config: JSONObject) {
        val parsed = extSourcesFrom(config)
        val rev = config.optLong(ExtKeys.REV, 0L)
        val on = if (config.has(ExtKeys.ON)) config.optBoolean(ExtKeys.ON, false) else true
        val fingerprint = fingerprint(parsed, rev)
        val changed: Boolean
        val revChanged: Boolean
        val first: Boolean
        val oldById: Map<String, ExtSource>
        synchronized(stateLock) {
            first = snapshotFingerprint == INITIAL_FINGERPRINT
            changed = fingerprint != snapshotFingerprint
            revChanged = rev != snapshotRev
            oldById = snapshotSources.associateBy { it.id }
            if (ctx != null) appContext = ctx
            snapshotConfig = config
            snapshotOn = on
            snapshotSources = parsed
            if (changed) snapshotFingerprint = fingerprint
            snapshotRev = rev
        }
        if (changed) {
            // 源集合/脚本版本变化：让旧轮次与旧取址在新配置下立即失效，再关闭旧适配器。
            generation.incrementAndGet()
            // 脚本更新后旧的搜索/取址结果可能已过期；同时阻止旧任务把迟到结果写回新缓存。
            clearCaches()
            invalidateAdapters()
            pruneHealth(parsed, oldById, revChanged)
            GlassLog.i("ext config count=${parsed.size} enabled=${parsed.count { it.enabled }} rev=$rev")
        }
        if (changed && ctx != null && ExtStore.isHost(ctx)) scheduleSync(ctx, config)
        if (first) {
            // 纯匹配自检不依赖 Android/网络；每个进程首次 configure 时跑一次并写日志。
            val failed = listOf(ExtSearchSelfTest.run(),OptionSelfTest.run()).filter { it.isNotEmpty() }.joinToString("; ")
            if (failed.isEmpty()) GlassLog.i("ext selftest ok") else GlassLog.w("ext selftest fail=$failed")
        }
    }

    private fun fingerprint(sources: List<ExtSource>, rev: Long): String = buildString {
        append(rev).append('|')
        for (s in sources) {
            append(s.id).append(',').append(s.kind.id).append(',').append(s.updatedAt).append(',')
                .append(s.size).append(',').append(if (s.enabled) '1' else '0').append(';')
        }
    }

    /** 当前配置中的全部源（含未启用），按 extSources 顺序。 */
    fun sources(): List<ExtSource> = snapshotSources

    /** 已启用的源，按优先级。 */
    fun enabledSources(): List<ExtSource> = snapshotSources.filter { it.enabled }

    /**
     * 是否有“可用”的源：已启用 + 支持搜索 + 支持取址。不检查 extOn（由调用方检查）。
     * 注意：playback 现有代码按 Boolean 调用本函数；需要列表请用 [enabledSources]。
     */
    fun enabled(): Boolean = snapshotSources.any { it.enabled && it.supportsSearch && it.supportsPlay }

    /** 本轮是否允许发起搜索：配置里显式 extOn=false 时拒绝；未给出 extOn 时视作允许。 */
    private fun switchOn(): Boolean = snapshotConfig != null && snapshotOn

    fun inspect(script: String, kind: ExtKind? = null): ExtInspect =
        runCatching { ExtRuntimeApi.inspect(script, kind) }
            .getOrElse { ExtInspect(kind = kind, error = "脚本检查失败") }

    // ── 引擎/适配器生命周期 ─────────────────────────────────────────────────────

    private class AdapterSlot(
        val key: String,
        val source: ExtSource,
        val adapter: ExtAdapter,
    ) {
        private val lock = ReentrantLock()

        /**
         * 在 deadline 内取得适配器调用权并执行 [block]。等待超时/中断返回 null，
         * 不把内部异常泄漏给调用方（由 block 的调用点捕获）。
         */
        fun <T> call(deadline: Long, block: (ExtAdapter) -> T): T? {
            val wait = deadline - System.currentTimeMillis()
            if (wait <= 0L) return null
            val acquired = try {
                lock.tryLock(wait, TimeUnit.MILLISECONDS)
            } catch (e: InterruptedException) {
                Thread.currentThread().interrupt()
                return null
            }
            if (!acquired) return null
            try {
                return block(adapter)
            } finally {
                lock.unlock()
            }
        }
    }

    private val adapterLock = Any()
    private val adapters = HashMap<String, AdapterSlot>()      // sourceId → slot（adapterLock 保护）
    private val openLocks = HashMap<String, Any>()             // sourceId → 初始化互斥（adapterLock 保护）
    private val adapterEpoch = AtomicLong(0L)                  // 配置失效世代：防止旧 adapter 写回缓存

    private fun adapterKey(source: ExtSource): String = "${source.kind.id}:${source.updatedAt}:${source.size}"

    private fun invalidateAdapters() {
        val old: List<AdapterSlot>
        synchronized(adapterLock) {
            adapterEpoch.incrementAndGet()
            old = adapters.values.toList()
            adapters.clear()
            openLocks.clear()
        }
        for (slot in old) {
            runCatching { slot.adapter.close() }.onFailure { GlassLog.w("ext close ${it.javaClass.simpleName}") }
        }
        if (old.isNotEmpty()) GlassLog.i("ext adapters closed=${old.size}")
    }

    private fun openLock(sourceId: String): Any = synchronized(adapterLock) {
        openLocks.getOrPut(sourceId) { Any() }
    }

    /**
     * 取得（必要时创建）source 的适配器。同一 source 的初始化串行；打开失败会记健康度失败
     * （[recordHealth] 为 false 的测试路径不记）。脚本缺失时若宿主正在同步，短暂等待同步完成。
     */
    private fun adapterSlot(source: ExtSource, deadline: Long, recordHealth: Boolean): AdapterSlot? {
        val key = adapterKey(source)
        val epochAtEntry = adapterEpoch.get()
        synchronized(openLock(source.id)) {
            val existing = synchronized(adapterLock) { adapters[source.id] }
            if (existing != null && existing.key == key) return existing
            if (existing != null) {
                synchronized(adapterLock) { adapters.remove(source.id, existing) }
                runCatching { existing.adapter.close() }.onFailure { GlassLog.w("ext close ${it.javaClass.simpleName}") }
            }
            if (System.currentTimeMillis() >= deadline) return null
            val ctx = appContext ?: return null
            val started = System.currentTimeMillis()
            val script = readScript(ctx, source, deadline)
            if (script == null) {
                if (recordHealth) recordFailure(source.id, "script")
                GlassLog.w("ext init source=${source.id} ok=false reason=script")
                return null
            }
            val opened = try {
                ExtRuntimeApi.open(ctx, source, script)
            } catch (t: Throwable) {
                ExtOpened(error = t.javaClass.simpleName)
            }
            val adapter = opened.adapter
            if (adapter == null) {
                val reason = opened.error.ifBlank { "初始化失败" }
                if (recordHealth) recordFailure(source.id, "init:${safeText(reason).take(40)}")
                GlassLog.w("ext init source=${source.id} ok=false ms=${System.currentTimeMillis() - started} reason=${safeText(reason).take(60)}")
                return null
            }
            val slot = AdapterSlot(key, source, adapter)
            var stale = false
            synchronized(adapterLock) {
                if (adapterEpoch.get() != epochAtEntry) stale = true else adapters[source.id] = slot
            }
            if (stale) {
                runCatching { adapter.close() }.onFailure { GlassLog.w("ext close ${it.javaClass.simpleName}") }
                return null
            }
            GlassLog.i("ext init source=${source.id} ok=true ms=${System.currentTimeMillis() - started}")
            return slot
        }
    }

    /** 读取脚本；QQ 进程里若刚触发同步且尚未完成，最多等到 deadline 或 1.5s。 */
    private fun readScript(ctx: Context, source: ExtSource, deadline: Long): String? {
        var script = runCatching { ExtStore.read(ctx, source) }.getOrNull()
        if (script != null) return script
        if (!ExtStore.isHost(ctx)) return null
        val until = minOf(deadline, System.currentTimeMillis() + 1_500L)
        while (script == null && System.currentTimeMillis() < until && syncPending.get() > 0) {
            try {
                Thread.sleep(40L)
            } catch (e: InterruptedException) {
                Thread.currentThread().interrupt()
                break
            }
            script = runCatching { ExtStore.read(ctx, source) }.getOrNull()
        }
        return script
    }

    // ── 健康度 ──────────────────────────────────────────────────────────────────

    private class Health {
        var fails: Int = 0
        var cooldownUntil: Long = 0L
        var lastError: String = ""
    }

    private val healthLock = Any()
    private val health = HashMap<String, Health>()

    private fun isCooling(sourceId: String, now: Long): Boolean = synchronized(healthLock) {
        val h = health[sourceId]
        h != null && h.cooldownUntil > now
    }

    /** 连续失败达到 2 次进入 60s 冷却，之后每次失败翻倍，封顶 10 分钟。 */
    private fun recordFailure(sourceId: String, reason: String) {
        val now = System.currentTimeMillis()
        var until = 0L
        var fails = 0
        synchronized(healthLock) {
            val h = health.getOrPut(sourceId) { Health() }
            h.fails += 1
            h.lastError = safeText(reason).take(80)
            if (h.fails >= FAILURES_BEFORE_COOLDOWN) {
                val exponent = minOf(h.fails - FAILURES_BEFORE_COOLDOWN, 4)
                val delay = minOf(COOLDOWN_BASE_MS shl exponent, COOLDOWN_MAX_MS)
                h.cooldownUntil = now + delay
                until = h.cooldownUntil
                fails = h.fails
            }
        }
        if (until > 0L) GlassLog.w("ext cooldown source=$sourceId fails=$fails ms=${until - now}")
    }

    private fun recordSuccess(sourceId: String) {
        synchronized(healthLock) {
            val h = health[sourceId] ?: return
            h.fails = 0
            h.cooldownUntil = 0L
            h.lastError = ""
        }
    }

    /** 配置变化时清掉已删除/禁用/脚本已更新的源的健康状态；extRev 变化则全部清零。 */
    private fun pruneHealth(current: List<ExtSource>, oldById: Map<String, ExtSource>, revChanged: Boolean) {
        synchronized(healthLock) {
            if (revChanged) {
                health.clear()
                return
            }
            val byId = current.associateBy { it.id }
            val iterator = health.entries.iterator()
            while (iterator.hasNext()) {
                val id = iterator.next().key
                val source = byId[id]
                val old = oldById[id]
                if (source == null || !source.enabled ||
                    (old != null && (old.updatedAt != source.updatedAt || old.size != source.size))
                ) iterator.remove()
            }
        }
    }

    // ── 缓存 ────────────────────────────────────────────────────────────────────

    private class LruMap<K, V>(private val max: Int) {
        private val lock = Any()
        private val map = LinkedHashMap<K, V>(16, 0.75f, true)

        fun get(key: K): V? = synchronized(lock) { map[key] }

        fun put(key: K, value: V) {
            synchronized(lock) {
                map[key] = value
                if (map.size > max) {
                    val iterator = map.entries.iterator()
                    while (map.size > max && iterator.hasNext()) {
                        iterator.next()
                        iterator.remove()
                    }
                }
            }
        }

        fun remove(key: K) {
            synchronized(lock) { map.remove(key) }
        }

        fun clear() {
            synchronized(lock) { map.clear() }
        }
    }

    private data class SearchKey(val sourceId: String, val keyword: String, val page: Int)
    private class SearchEntry(val items: List<ExtCandidate>, val until: Long)
    private data class ResolveKey(val sourceId: String, val candidateKey: String, val quality: String)
    private class ResolveEntry(val resolved: ExtResolved?, val until: Long)

    private val searchCache = LruMap<SearchKey, SearchEntry>(SEARCH_CACHE_MAX)
    private val resolveCache = LruMap<ResolveKey, ResolveEntry>(RESOLVE_CACHE_MAX)
    private val cacheEpoch = AtomicLong(0L)

    /** 清空搜索/取址缓存；进行中的请求仍可完成，但不会把旧结果写回新缓存。 */
    fun clearCaches() {
        cacheEpoch.incrementAndGet()
        searchCache.clear()
        resolveCache.clear()
    }

    private fun cachedSearch(key: SearchKey, now: Long): List<ExtCandidate>? {
        val entry = searchCache.get(key) ?: return null
        if (entry.until <= now) {
            searchCache.remove(key)
            return null
        }
        return entry.items
    }

    private fun cachedResolve(key: ResolveKey, now: Long): ResolveEntry? {
        val entry = resolveCache.get(key) ?: return null
        if (entry.until <= now) {
            resolveCache.remove(key)
            return null
        }
        return entry
    }

    // ── 单飞 ────────────────────────────────────────────────────────────────────

    private class ResolveFlight {
        val latch = CountDownLatch(1)
        @Volatile var result: ExtResolved? = null
    }

    private val inFlight = ConcurrentHashMap<ResolveKey, ResolveFlight>()

    // ── 取消 ────────────────────────────────────────────────────────────────────

    /** 取消进行中的搜索/取址：递增世代即可，不等同于关闭引擎。 */
    fun cancel() {
        generation.incrementAndGet()
    }

    private fun stillValid(gen: Long, valid: () -> Boolean): Boolean =
        gen == generation.get() && runCatching { valid() }.getOrDefault(false)

    // ── 搜索 ────────────────────────────────────────────────────────────────────

    private class SourceOutcome(val items: List<ExtCandidate> = emptyList(), val error: String = "")

    private fun roundSources(requirePlay: Boolean): List<ExtSource> {
        val eligible = snapshotSources.filter { it.enabled && it.supportsSearch && (!requirePlay || it.supportsPlay) }
        if (eligible.isEmpty()) return emptyList()
        val now = System.currentTimeMillis()
        val ready = eligible.filter { !isCooling(it.id, now) }
        // 全部源都在冷却时忽略冷却尝试一次（不修改冷却状态；成功会自然清零）。
        return if (ready.isNotEmpty()) ready else eligible
    }

    private fun sourceOrder(): Map<String, Int> = snapshotSources.withIndex().associate { it.value.id to it.index }

    /**
     * 单源搜索（带缓存）。错误/超时按条件记健康度失败；无结果算成功；不缓存错误。
     * [shouldRecord] 在失败时求值：轮次已取消/被其它源抢先时不记失败。
     */
    private fun searchOne(
        source: ExtSource,
        query: ExtQuery,
        deadline: Long,
        recordHealth: Boolean,
        shouldRecord: () -> Boolean,
    ): SourceOutcome {
        val now = System.currentTimeMillis()
        if (now >= deadline) return SourceOutcome(error = "超时")
        val key = SearchKey(source.id, query.keyword, 0)
        val epoch = cacheEpoch.get()
        cachedSearch(key, now)?.let { return SourceOutcome(items = it) }

        val started = now
        val slot = adapterSlot(source, deadline, recordHealth) ?: return SourceOutcome(error = "初始化失败")
        val remaining = deadline - System.currentTimeMillis()
        if (remaining <= 0L) return SourceOutcome(error = "超时")
        val timeout = minOf(SEARCH_TIMEOUT_MS, remaining).coerceAtLeast(1L).toInt()
        var thrown: String? = null
        val page: ExtSearchPage? = try {
            slot.call(deadline) { it.search(query, 0, SEARCH_LIMIT, timeout) }
        } catch (t: Throwable) {
            thrown = t.javaClass.simpleName
            null
        }
        val done = System.currentTimeMillis()
        if (page == null) {
            val failure = if (thrown != null) "search:$thrown" else "search:timeout"
            if (recordHealth && shouldRecord()) recordFailure(source.id, failure)
            GlassLog.w("ext search source=${source.id} n=0 ms=${done - started} error=$failure")
            return SourceOutcome(error = "搜索失败")
        }
        if (page.items.isEmpty() && page.error.isNotBlank()) {
            val reason = safeText(page.error).take(60)
            if (recordHealth && shouldRecord()) recordFailure(source.id, "search:$reason")
            GlassLog.w("ext search source=${source.id} n=0 ms=${done - started} error=$reason")
            return SourceOutcome(error = reason)
        }
        if (recordHealth && shouldRecord()) recordSuccess(source.id)
        GlassLog.i(
            "ext search source=${source.id} n=${page.items.size} ms=${done - started}" +
                if (page.error.isNotBlank()) " partial=true" else ""
        )
        if (page.error.isBlank() && cacheEpoch.get() == epoch) {
            searchCache.put(key, SearchEntry(page.items, done + SEARCH_TTL_MS))
        }
        return SourceOutcome(items = page.items)
    }

    /**
     * 只做并发搜索：每源一次 search（缓存 5min），评分 ≥ 阈值后按“分数→来源→平台→时长差”
     * 排序并跨源去重。不取址。超时/取消后尽快返回已收集的结果；全部失败时给出简短 error。
     */
    fun search(
        query: ExtQuery,
        timeoutMs: Int = 8000,
        valid: () -> Boolean = { true },
    ): ExtSearchResult {
        val started = System.currentTimeMillis()
        val deadline = started + timeoutMs.coerceAtLeast(1)
        val gen = generation.get()
        if (!stillValid(gen, valid)) return ExtSearchResult(error = CANCELLED)
        if (!switchOn()) return ExtSearchResult(error = NO_SOURCES)
        val sources = roundSources(requirePlay = false)
        if (sources.isEmpty()) return ExtSearchResult(error = NO_SOURCES)

        val aborted = AtomicBoolean(false)
        fun alive() = !aborted.get() && stillValid(gen, valid)
        val futures = ArrayList<Future<SourceOutcome>>(sources.size)
        for (source in sources) {
            futures += workers.submit<SourceOutcome> {
                try {
                    if (!alive()) SourceOutcome(error = "cancelled")
                    else searchOne(
                        source, query, deadline, recordHealth = true,
                        shouldRecord = { !aborted.get() && stillValid(gen, valid) && System.currentTimeMillis() < deadline },
                    )
                } catch (t: Throwable) {
                    GlassLog.w("ext search source=${source.id} ${t.javaClass.simpleName}")
                    SourceOutcome(error = "搜索失败")
                }
            }
        }

        val items = ArrayList<ExtCandidate>()
        var failures = 0
        var successes = 0
        try {
            for (future in futures) {
                while (true) {
                    if (!alive()) {
                        aborted.set(true)
                        break
                    }
                    val left = deadline - System.currentTimeMillis()
                    if (left <= 0L) break
                    try {
                        val outcome = future.get(minOf(left, 100L), TimeUnit.MILLISECONDS)
                        if (outcome.error.isNotBlank()) failures++ else successes++
                        items += outcome.items
                        break
                    } catch (e: TimeoutException) {
                        continue
                    } catch (e: ExecutionException) {
                        failures++
                        break
                    } catch (e: InterruptedException) {
                        Thread.currentThread().interrupt()
                        aborted.set(true)
                        break
                    }
                }
                if (aborted.get() || System.currentTimeMillis() >= deadline) {
                    aborted.set(true)
                    break
                }
            }
        } finally {
            aborted.set(true)
            for (future in futures) if (!future.isDone) future.cancel(false)
        }

        if (!stillValid(gen, valid)) return ExtSearchResult(error = CANCELLED)
        if (items.isEmpty()) {
            if (failures > 0 && successes == 0) return ExtSearchResult(error = "搜索失败，请稍后重试")
            return ExtSearchResult()
        }
        val ranked = ExtSearch.distinct(ExtSearch.rank(query, items, sourceOrder()))
        return ExtSearchResult(candidates = ranked.map { it.candidate })
    }

    /**
     * 单源搜索结果（播放页“更换音源”面板 / 单源诊断）：只查询 [sourceId] 这一个源，不等待其它源，
     * 调用方可以并发为每个源各开一个线程调用。
     *
     * - 源只需存在于当前配置快照；忽略 enabled / extOn / 冷却（面板只列已启用源，显式查询不再二次限制）。
     * - 沿用搜索缓存、单源超时（≤6s 且受 [timeoutMs] 约束）与取消世代/[valid] 检查；不写健康度。
     * - 返回评分 ≥ 0.78 的命中，按 [ExtSearch.scored]（分数→来源→平台→时长差）排序、去重、最多 8 条。
     * - 无命中返回空列表；失败返回简短 error；valid=false/已取消返回 error=CANCELLED。
     */
    fun searchSource(
        sourceId: String,
        query: ExtQuery,
        timeoutMs: Int = 6000,
        valid: () -> Boolean = { true },
    ): ExtSearchResult {
        val deadline = System.currentTimeMillis() + timeoutMs.coerceAtLeast(1)
        val gen = generation.get()
        if (!stillValid(gen, valid)) return ExtSearchResult(error = CANCELLED)
        val source = snapshotSources.firstOrNull { it.id == sourceId }
            ?: return ExtSearchResult(error = "未找到该音源")
        val outcome = try {
            searchOne(source, query, deadline, recordHealth = false, shouldRecord = { false })
        } catch (t: Throwable) {
            GlassLog.w("ext search source=${source.id} ${t.javaClass.simpleName}")
            SourceOutcome(error = "搜索失败")
        }
        if (!stillValid(gen, valid)) return ExtSearchResult(error = CANCELLED)
        if (outcome.items.isEmpty()) {
            return if (outcome.error.isNotBlank()) ExtSearchResult(error = outcome.error.take(60)) else ExtSearchResult()
        }
        val rankedAll = ExtSearch.rank(query, outcome.items, mapOf(sourceId to 0))
        val all = rankedAll.map { it.candidate }
        val ranked = ExtSearch.distinct(rankedAll).take(SOURCE_PANEL_LIMIT)
        return ExtSearchResult(candidates = ranked.map { it.candidate }, pool = all.take(60))
    }

    // ── 取址 ────────────────────────────────────────────────────────────────────

    private fun resolveInternal(
        candidate: ExtCandidate,
        quality: ExtQuality,
        deadline: Long,
        alive: () -> Boolean,
        recordHealth: Boolean,
        allowDisabled: Boolean,
    ): ExtResolved? {
        if (!alive() || System.currentTimeMillis() >= deadline) return null
        val source = snapshotSources.firstOrNull { it.id == candidate.sourceId } ?: return null
        if (!allowDisabled && (!source.enabled || !source.supportsPlay)) return null

        val key = ResolveKey(candidate.sourceId, candidate.key, quality.id)
        val now = System.currentTimeMillis()
        cachedResolve(key, now)?.let { return it.resolved }

        val flight = ResolveFlight()
        val existing = inFlight.putIfAbsent(key, flight)
        if (existing != null) {
            // 已有同候选同质量在解析：等待其完成（受自己的 valid/世代/deadline 约束）。
            while (true) {
                if (!alive() || System.currentTimeMillis() >= deadline) return null
                val left = deadline - System.currentTimeMillis()
                if (left <= 0L) return null
                val done = try {
                    existing.latch.await(minOf(left, 100L), TimeUnit.MILLISECONDS)
                } catch (e: InterruptedException) {
                    Thread.currentThread().interrupt()
                    return null
                }
                if (done) break
            }
            if (!alive() || System.currentTimeMillis() > deadline) return null
            return existing.result
        }

        var result: ExtResolved? = null
        try {
            val cached = cachedResolve(key, System.currentTimeMillis())
            result = if (cached != null) {
                cached.resolved
            } else {
                val epoch = cacheEpoch.get()
                doResolve(source, candidate, quality, key, deadline, alive, recordHealth, epoch)
            }
        } finally {
            flight.result = result
            flight.latch.countDown()
            inFlight.remove(key, flight)
        }
        return result
    }

    private fun doResolve(
        source: ExtSource,
        candidate: ExtCandidate,
        quality: ExtQuality,
        key: ResolveKey,
        deadline: Long,
        alive: () -> Boolean,
        recordHealth: Boolean,
        epoch: Long,
    ): ExtResolved? {
        val started = System.currentTimeMillis()
        if (!alive() || started >= deadline) return null
        val slot = adapterSlot(source, deadline, recordHealth) ?: return null
        val remaining = deadline - System.currentTimeMillis()
        if (remaining <= 0L) return null
        val timeout = minOf(RESOLVE_TIMEOUT_MS, remaining).coerceAtLeast(1L).toInt()
        var thrown: String? = null
        val resolved: ExtResolved? = try {
            slot.call(deadline) { it.resolve(candidate, quality, timeout) }
        } catch (t: Throwable) {
            thrown = t.javaClass.simpleName
            null
        }
        val now = System.currentTimeMillis()
        if (resolved == null || resolved.url.isBlank()) {
            val reason = if (thrown != null) "resolve:$thrown" else "resolve"
            if (recordHealth && alive() && System.currentTimeMillis() < deadline) recordFailure(source.id, reason)
            if (alive() && cacheEpoch.get() == epoch) {
                resolveCache.put(key, ResolveEntry(null, now + NEGATIVE_TTL_MS))
            }
            GlassLog.w("ext resolve source=${source.id} ok=false ms=${now - started} stage=resolve")
            return null
        }
        if (!alive() || now >= deadline) return null

        val probeBudget = minOf(PROBE_TIMEOUT_MS, deadline - now).coerceAtLeast(1L).toInt()
        val probed: ExtResolved? = try {
            ExtProbe.validate(resolved, probeBudget)
        } catch (t: Throwable) {
            GlassLog.w("ext probe ${t.javaClass.simpleName}")
            null
        }
        val done = System.currentTimeMillis()
        if (probed == null || probed.url.isBlank()) {
            if (recordHealth && alive() && done < deadline) recordFailure(source.id, "probe")
            if (alive() && cacheEpoch.get() == epoch) {
                resolveCache.put(key, ResolveEntry(null, done + NEGATIVE_TTL_MS))
            }
            GlassLog.w("ext resolve source=${source.id} ok=false ms=${done - started} stage=probe")
            return null
        }
        if (!alive() || done > deadline) return null
        if (cacheEpoch.get() == epoch) {
            val until = if (probed.expiresAt > 0L) minOf(probed.expiresAt, done + RESOLVE_TTL_MS) else done + RESOLVE_TTL_MS
            if (until > done) resolveCache.put(key, ResolveEntry(probed, until))
        }
        if (recordHealth) recordSuccess(source.id)
        GlassLog.i(
            "ext resolve source=${source.id} ok=true ms=${done - started} size=${probed.size}" +
                " quality=${probed.quality.ifBlank { quality.id }}"
        )
        return probed
    }

    /**
     * 对单个候选取址：源必须仍已启用；带正/负缓存、单飞、取消检查；取址后经 ExtProbe 校验。
     * 任何异常都转成 null（调用方给出用户提示）。
     */
    fun resolve(
        candidate: ExtCandidate,
        quality: ExtQuality = ExtQuality.HIGH,
        timeoutMs: Int = 8000,
        valid: () -> Boolean = { true },
    ): ExtResolved? {
        val deadline = System.currentTimeMillis() + timeoutMs.coerceAtLeast(1)
        val gen = generation.get()
        if (!stillValid(gen, valid)) return null
        return try {
            resolveInternal(
                candidate, quality, deadline,
                alive = { stillValid(gen, valid) },
                recordHealth = true, allowDisabled = false,
            )
        } catch (t: Throwable) {
            GlassLog.w("ext resolve ${t.javaClass.simpleName}")
            null
        }
    }

    // ── 并发搜索 + 首响应取址 ────────────────────────────────────────────────────

    private class Winner(val candidate: ExtCandidate, val resolved: ExtResolved, val score: Double, val at: Long)

    private class Round(size: Int) {
        val remaining = AtomicInteger(size)
        val winner = AtomicReference<Winner?>(null)
        val stop = AtomicBoolean(false)
        val finished = CountDownLatch(1)
    }

    private fun runRoundSource(
        source: ExtSource,
        query: ExtQuery,
        quality: ExtQuality,
        order: Map<String, Int>,
        deadline: Long,
        gen: Long,
        valid: () -> Boolean,
        round: Round,
        recordHealth: Boolean,
    ) {
        fun alive(): Boolean = !round.stop.get() && stillValid(gen, valid) && System.currentTimeMillis() < deadline
        if (!alive()) return
        val outcome = searchOne(
            source, query, deadline, recordHealth,
            shouldRecord = { !round.stop.get() && stillValid(gen, valid) && System.currentTimeMillis() < deadline },
        )
        if (!alive()) return
        val hits = ExtSearch.rank(query, outcome.items, order).take(TOP_CANDIDATES)
        for (hit in hits) {
            if (!alive()) return
            val resolved = resolveInternal(
                hit.candidate, quality, deadline,
                alive = { alive() },
                recordHealth = recordHealth, allowDisabled = false,
            ) ?: continue
            if (!alive()) return
            val at = System.currentTimeMillis()
            if (at > deadline) return
            if (round.winner.compareAndSet(null, Winner(hit.candidate, resolved, hit.score, at))) {
                round.stop.set(true)
                round.finished.countDown()
            }
            return
        }
    }

    /**
     * 并发搜索 + 首响应取址：所有可用源并行 search；每个源按分数取前 2 个候选依次
     * resolve+probe；第一个拿到可用地址的候选立即获胜，其它源在下一个检查点退出。
     * 总预算 [timeoutMs] 到点立即返回失败；旧轮次在 cancel()/valid()=false 后 ≤50ms 退出等待。
     */
    fun searchAndResolve(
        query: ExtQuery,
        quality: ExtQuality = ExtQuality.HIGH,
        timeoutMs: Int = 12000,
        valid: () -> Boolean = { true },
        onStatus: (String) -> Unit = {},
    ): ExtPlayResult {
        val started = System.currentTimeMillis()
        val deadline = started + timeoutMs.coerceAtLeast(1)
        val gen = generation.get()
        fun fail(message: String): ExtPlayResult =
            ExtPlayResult(error = message, elapsedMs = System.currentTimeMillis() - started)

        if (!stillValid(gen, valid)) return fail(CANCELLED)
        if (!switchOn()) return fail(NO_SOURCES)
        val sources = roundSources(requirePlay = true)
        if (sources.isEmpty()) return fail(NO_SOURCES)

        val order = sourceOrder()
        val round = Round(sources.size)
        val status: ScheduledFuture<*>? = try {
            statusTimer.schedule({
                runCatching {
                    if (round.winner.get() == null && !round.stop.get() && stillValid(gen, valid)) {
                        onStatus("正在通过 ${sources.size} 个音源寻找可播放版本…")
                    }
                }.onFailure { GlassLog.w("ext status ${it.javaClass.simpleName}") }
            }, STATUS_DELAY_MS, TimeUnit.MILLISECONDS)
        } catch (t: Throwable) {
            null
        }

        val futures = ArrayList<Future<*>>(sources.size)
        for (source in sources) {
            futures += workers.submit {
                try {
                    runRoundSource(source, query, quality, order, deadline, gen, valid, round, recordHealth = true)
                } catch (t: Throwable) {
                    GlassLog.w("ext round source=${source.id} ${t.javaClass.simpleName}")
                } finally {
                    if (round.remaining.decrementAndGet() == 0) round.finished.countDown()
                }
            }
        }

        var validNow = true
        try {
            while (true) {
                if (round.winner.get() != null) break
                if (!stillValid(gen, valid)) {
                    validNow = false
                    break
                }
                val left = deadline - System.currentTimeMillis()
                if (left <= 0L) break
                try {
                    if (round.finished.await(minOf(left, 50L), TimeUnit.MILLISECONDS)) break
                } catch (e: InterruptedException) {
                    Thread.currentThread().interrupt()
                    validNow = false
                    break
                }
            }
        } finally {
            round.stop.set(true)
            runCatching { status?.cancel(false) }
            for (future in futures) if (!future.isDone) future.cancel(false)
        }

        if (!validNow || !stillValid(gen, valid)) return fail(CANCELLED)
        val won = round.winner.get()?.takeIf { it.at <= deadline }
        if (won != null) {
            val elapsed = System.currentTimeMillis() - started
            GlassLog.i("ext winner source=${won.candidate.sourceId} score=${formatScore(won.score)} ms=$elapsed")
            return ExtPlayResult(
                candidate = won.candidate, resolved = won.resolved,
                sourceName = won.candidate.sourceName, error = "", elapsedMs = elapsed,
            )
        }
        return fail("未找到匹配的可播放音源（已尝试 ${sources.size} 个）")
    }

    // ── 设置页“测试音源” ────────────────────────────────────────────────────────

    /**
     * 只针对一个源：忽略启用/冷却/extOn 与健康度，search 后按分数取前若干候选依次
     * resolve+probe，第一条命中即成功。不写缓存之外的状态，不抛出异常。
     */
    fun test(
        sourceId: String,
        query: ExtQuery,
        quality: ExtQuality = ExtQuality.HIGH,
        timeoutMs: Int = 12000,
    ): ExtTestResult {
        val started = System.currentTimeMillis()
        val deadline = started + timeoutMs.coerceAtLeast(1)
        val gen = generation.get()
        val ctx = appContext ?: return ExtTestResult(message = "尚未初始化音源目录")
        if (query.title.isBlank()) return ExtTestResult(message = "请先填写歌名或关键词")
        val source = snapshotSources.firstOrNull { it.id == sourceId } ?: return ExtTestResult(message = "未找到该音源")
        if (readScript(ctx, source, deadline) == null) {
            return ExtTestResult(message = "音源脚本不存在，请重新同步或导入")
        }
        val outcome = try {
            searchOne(source, query, deadline, recordHealth = false, shouldRecord = { false })
        } catch (t: Throwable) {
            GlassLog.w("ext test search ${t.javaClass.simpleName}")
            SourceOutcome(error = "搜索失败")
        }
        if (gen != generation.get()) return ExtTestResult(message = "测试已取消")
        val items = outcome.items
        if (items.isEmpty()) {
            return ExtTestResult(
                message = if (outcome.error.isNotBlank()) "搜索失败：${outcome.error.take(60)}" else "搜索无结果（音源未返回候选）",
            )
        }
        val ranked = ExtSearch.scored(query, items, mapOf(source.id to 0))
        val matched = ranked.filter { it.score > 0.0 && it.score >= ExtSearch.THRESHOLD }
        val pool = when {
            matched.isNotEmpty() -> matched
            ranked.any { it.score > 0.0 } -> ranked.filter { it.score > 0.0 }
            else -> ranked
        }
        val first = pool.first().candidate
        val firstTitle = first.title.take(120)
        var resolvedOk = false
        for (item in pool.take(3)) {
            if (gen != generation.get() || System.currentTimeMillis() >= deadline) break
            val resolved = try {
                resolveInternal(
                    item.candidate, quality, deadline,
                    alive = { gen == generation.get() && System.currentTimeMillis() < deadline },
                    recordHealth = false, allowDisabled = true,
                )
            } catch (t: Throwable) {
                GlassLog.w("ext test resolve ${t.javaClass.simpleName}")
                null
            }
            if (resolved != null) {
                resolvedOk = true
                break
            }
        }
        val elapsed = System.currentTimeMillis() - started
        GlassLog.i("ext test source=${source.id} candidates=${items.size} resolved=$resolvedOk ms=$elapsed")
        return when {
            resolvedOk -> ExtTestResult(
                candidates = items.size, first = firstTitle, resolved = true,
                message = "已取得可播放地址（${quality.label}）",
            )
            gen != generation.get() -> ExtTestResult(items.size, firstTitle, false, "测试已取消")
            System.currentTimeMillis() >= deadline -> ExtTestResult(
                items.size, firstTitle, false, "测试超时：搜索成功，但取址或探测未在 ${timeoutMs}ms 内完成",
            )
            else -> ExtTestResult(
                items.size, firstTitle, false,
                "搜索到候选，但前 ${minOf(3, pool.size)} 条均未能取址或通过探测",
            )
        }
    }

    // ── 杂项 ────────────────────────────────────────────────────────────────────

    /** 日志/错误里的短文本：去掉 URL 样式的 token，限制长度。 */
    private fun safeText(raw: String): String {
        val text = raw.replace(Regex("https?://\\S+"), "<url>").replace(Regex("\\s+"), " ").trim()
        return text.take(80)
    }

    private fun formatScore(score: Double): String = String.format(java.util.Locale.ROOT, "%.3f", score)
}
