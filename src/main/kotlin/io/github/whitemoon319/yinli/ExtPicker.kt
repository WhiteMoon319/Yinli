package io.github.whitemoon319.yinli

import android.app.Activity
import android.app.Dialog
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.Window
import android.view.WindowInsets
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.lang.ref.WeakReference
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.ThreadFactory
import java.util.concurrent.atomic.AtomicLong

/**
 * 播放页“更换音源”面板（QQ 音乐主进程，View 实现，不依赖 Compose）。
 *
 * 面板打开后立即对每个已启用音源并发调用 [ExtCatalog.searchSource]，逐源展示
 * “搜索中… / N 个匹配 / 未找到匹配 / 失败”，点按某条候选即通过 [ExtPlayer.play]
 * 替换播放；“自动选择最快可用版本”走 [ExtCatalog.searchAndResolve]（首个通过匹配
 * 与音频探测的版本）。搜索与取址/播放都在后台线程，UI 更新统一回到主线程。
 *
 * 关闭面板、切歌、关闭扩展音源或宿主 Activity 销毁时，`valid` 立即失效并递增世代，
 * 迟到的搜索结果与播放结果会被丢弃；不会调用全局 [ExtCatalog.cancel] 影响其它流程。
 */
internal object ExtPicker {
    private var active: WeakReference<PickerSheet>? = null

    /** 入口：由播放页的“换源/更换音源”按钮调用（主线程）。 */
    fun open(act: Activity, track: Track) {
        if (act.isFinishing || act.isDestroyed) return
        fun prompt(message: String) {
            runCatching { Toast.makeText(act, message, Toast.LENGTH_SHORT).show() }
        }
        if (track.title.isBlank()) {
            prompt("当前歌曲信息不完整，无法更换音源")
            return
        }
        if (Yinli.stopped) {
            prompt("扩展音源暂不可用，请稍后重试")
            return
        }
        if (!Yinli.enabled(ExtKeys.ON)) {
            prompt("请先在音璃设置 → 扩展音源开启并添加音源")
            return
        }
        val sources = runCatching { ExtCatalog.enabledSources() }.getOrDefault(emptyList())
        if (sources.isEmpty() || !runCatching { ExtCatalog.enabled() }.getOrDefault(false)) {
            prompt("未找到可用的扩展音源，请先在音璃设置 → 扩展音源导入并启用")
            return
        }
        val showing = active?.get()
        if (showing != null && showing.isShowing) {
            if (showing.trackKey == track.key && showing.belongsTo(act)) return // 当前 Activity 已打开同一首歌
            runCatching { showing.dismiss() }
        }
        val sheet = PickerSheet(act, track, sources)
        active = WeakReference(sheet)
        runCatching {
            sheet.show()
            sheet.begin()
        }.onFailure {
            GlassLog.w("ext picker open ${it.javaClass.simpleName}")
            runCatching { sheet.dismiss() }
            prompt("暂时无法打开换源面板，请稍后重试")
        }
    }

    /** Whether a source picker is currently visible. Safe to poll from the auto-replace sampler. */
    fun isOpen(): Boolean = active?.get()?.isShowing == true

    /** Closes the visible picker, if any. Must be called on the main thread. */
    fun dismissActive() {
        active?.get()?.let { runCatching { it.dismiss() } }
    }

    private class PickerSheet(
        private val host: Activity,
        private val track: Track,
        private val sources: List<ExtSource>,
    ) : Dialog(host, android.R.style.Theme_DeviceDefault_NoActionBar) {
        private val main = Handler(Looper.getMainLooper())
        private val root = FrameLayout(host)
        private val panel = LinearLayout(host)
        private val scroll = ScrollView(host)
        private val content = LinearLayout(host)
        private val query = ExtQuery(track.title, track.artist, track.album, track.duration)
        private val quality = ExtQuality.of(Yinli.config.txt(ExtKeys.QUALITY))
        private val key = track.key
        private val generation = AtomicLong(0L)
        private val groups = LinkedHashMap<String, Group>()
        private var searchPool: ExecutorService = Executors.newSingleThreadExecutor(pickerThread("YinliExtPickSearch"))
        private val player = Executors.newSingleThreadExecutor(pickerThread("YinliExtPickPlay"))
        private val accent: Int = if (Yinli.enabled("dynamic")) Yinli.track.accent else YinliUi.accent(true)
        private val white = 0xfff5f7fa.toInt()
        private val muted = 0xb3ffffff.toInt()
        private val dim = 0x99ffffff.toInt()
        private val red = 0xffffa8a8.toInt()
        @Volatile private var closed = false
        private var playing = false
        private var pending = 0
        private var hits = 0
        private var failures = 0
        private val autoButton: TextView
        private val statusView: TextView
        private val banner: LinearLayout
        private val bannerText: TextView

        val trackKey: String get() = key
        fun belongsTo(activity: Activity): Boolean = host === activity

        private fun dp(n: Int): Int = root.dp(n)

        private val ticker = object : Runnable {
            override fun run() {
                if (closed) return
                if (!alive()) {
                    dismiss()
                    return
                }
                main.postDelayed(this, 500L)
            }
        }

        init {
            requestWindowFeature(Window.FEATURE_NO_TITLE)
            setCancelable(true)
            setCanceledOnTouchOutside(true)
            val w = requireNotNull(window)
            w.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            w.setDimAmount(YinliUi.dialogDim)
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            w.setGravity(Gravity.BOTTOM)
            w.setWindowAnimations(0)
            w.setDecorFitsSystemWindows(false)
            @Suppress("DEPRECATION")
            w.statusBarColor = Color.TRANSPARENT
            w.isStatusBarContrastEnforced = false
            @Suppress("DEPRECATION")
            w.navigationBarColor = Color.TRANSPARENT
            w.isNavigationBarContrastEnforced = false

            val base = mix(YinliUi.page(true), accent, .115f)
            root.setBackgroundColor(Color.TRANSPARENT)
            root.setPadding(dp(12), dp(8), dp(12), dp(8))
            root.setOnClickListener { dismiss() }

            panel.orientation = LinearLayout.VERTICAL
            panel.isClickable = true
            panel.background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(mix(base, Color.WHITE, .09f), base),
            ).apply {
                cornerRadius = dp(YinliUi.playerRadius).toFloat()
                setStroke(maxOf(1, dp(1) / 2), 0x38ffffff)
            }

            panel.addView(
                View(host).apply { background = round(0x60ffffff, 3) },
                LinearLayout.LayoutParams(dp(34), dp(4)).apply {
                    gravity = Gravity.CENTER_HORIZONTAL
                    topMargin = dp(9)
                    bottomMargin = dp(4)
                },
            )

            // 头部：更换音源 + 当前歌曲
            val head = LinearLayout(host).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(16), dp(8), dp(16), dp(8))
            }
            val top = LinearLayout(host).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            top.addView(text("更换音源", 13, dim, 600), LinearLayout.LayoutParams(0, -2, 1f))
            top.addView(
                text("关闭", 13, 0xccffffff.toInt(), 550).apply {
                    setPadding(dp(8), dp(4), 0, dp(4))
                    clickable(this) { dismiss() }
                },
                -2,
                -2,
            )
            head.addView(top, -1, -2)
            head.addView(text(track.title, 19, white, 700), LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(5) })
            val sub = listOf(track.artist.trim(), track.album.trim()).filter { it.isNotEmpty() }.joinToString(" · ")
            if (sub.isNotEmpty()) {
                head.addView(text(sub, 13, muted, 450), LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })
            }
            panel.addView(head, -1, -2)

            // 自动选择（走 ExtCatalog.searchAndResolve：最先通过匹配与探测的版本）
            autoButton = text("自动选择最快可用版本", 15, 0xff10251e.toInt(), 650).apply {
                gravity = Gravity.CENTER
                setPadding(dp(14), dp(12), dp(14), dp(12))
                minHeight = dp(48)
                background = round(accent, 17)
                clickable(this) { autoPick() }
            }
            panel.addView(
                autoButton,
                LinearLayout.LayoutParams(-1, -2).apply {
                    leftMargin = dp(16)
                    rightMargin = dp(16)
                    topMargin = dp(4)
                },
            )
            panel.addView(
                text("并发搜索已启用音源，采用最先通过匹配与音频校验的版本", 12, dim, 450, 2).apply {
                    setPadding(dp(18), dp(6), dp(18), 0)
                },
                -1,
                -2,
            )

            // 0 结果提示 + 重试
            banner = LinearLayout(host).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = round(alpha(accent, 36), 16)
                setPadding(dp(14), dp(10), dp(14), dp(10))
                visibility = View.GONE
            }
            bannerText = text("", 15, white, 650, 2)
            banner.addView(bannerText, LinearLayout.LayoutParams(0, -2, 1f))
            banner.addView(
                text("重试", 14, accent, 650).apply {
                    gravity = Gravity.CENTER
                    setPadding(dp(16), dp(8), dp(16), dp(8))
                    background = round(0x26ffffff, 12)
                    clickable(this) { retry() }
                },
                LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(10) },
            )
            panel.addView(
                banner,
                LinearLayout.LayoutParams(-1, -2).apply {
                    leftMargin = dp(16)
                    rightMargin = dp(16)
                    topMargin = dp(8)
                },
            )

            // 音源分组（可滚动）
            scroll.isVerticalScrollBarEnabled = false
            scroll.overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
            content.orientation = LinearLayout.VERTICAL
            content.setPadding(0, dp(4), 0, dp(4))
            scroll.addView(content, -1, -2)
            panel.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

            sources.forEachIndexed { index, source ->
                if (index > 0) {
                    content.addView(
                        View(host).apply { setBackgroundColor(0x14ffffff) },
                        LinearLayout.LayoutParams(-1, 1).apply {
                            leftMargin = dp(16)
                            rightMargin = dp(16)
                        },
                    )
                }
                val group = Group(source)
                groups[source.id] = group
                content.addView(group.container, -1, -2)
            }

            statusView = text("", 13, white, 500, 2).apply {
                setPadding(dp(18), dp(6), dp(18), dp(4))
                visibility = View.GONE
                accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            }
            panel.addView(statusView, -1, -2)

            panel.addView(
                text("关闭", 16, Color.WHITE, 600).apply {
                    gravity = Gravity.CENTER
                    background = round(0x19ffffff, 19)
                    clickable(this) { dismiss() }
                },
                LinearLayout.LayoutParams(-1, dp(49)).apply {
                    leftMargin = dp(12)
                    rightMargin = dp(12)
                    topMargin = dp(6)
                    bottomMargin = dp(10)
                },
            )

            root.addView(
                panel,
                FrameLayout.LayoutParams(-1, (host.resources.displayMetrics.heightPixels * .70f).toInt(), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL),
            )
            root.setOnApplyWindowInsetsListener { _, insets ->
                val pad = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                root.setPadding(dp(12) + pad.left, dp(8) + pad.top, dp(12) + pad.right, dp(8) + pad.bottom)
                val usable = (host.resources.displayMetrics.heightPixels - pad.top - pad.bottom).coerceAtLeast(1)
                val target = (usable * .70f).toInt()
                val lp = panel.layoutParams
                if (lp != null && lp.height != target) {
                    lp.height = target
                    panel.layoutParams = lp
                }
                insets
            }
            setContentView(root)
            setOnDismissListener { cleanup() }
        }

        override fun onStart() {
            super.onStart()
            window?.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
            panel.translationY = dp(42).toFloat()
            panel.alpha = 0f
            panel.animate().translationY(0f).alpha(1f).setInterpolator(DecelerateInterpolator(1.7f)).setDuration(220).start()
        }

        /** show() 之后调用：启动切歌/关闭监听并立即并发搜索各源。 */
        fun begin() {
            if (closed) return
            main.removeCallbacks(ticker)
            main.postDelayed(ticker, 500L)
            startSearch()
        }

        private fun alive(): Boolean {
            if (closed) return false
            if (Yinli.stopped || host.isFinishing || host.isDestroyed) return false
            if (!Yinli.enabled(ExtKeys.ON)) return false
            return key.isBlank() || Yinli.track.key == key
        }

        private fun cleanup() {
            if (closed) return
            closed = true
            generation.incrementAndGet()
            main.removeCallbacks(ticker)
            runCatching { searchPool.shutdownNow() }
            runCatching { player.shutdownNow() }
        }

        // ---------- 搜索 ----------

        private fun startSearch() {
            if (closed) return
            val id = generation.incrementAndGet()
            runCatching { searchPool.shutdownNow() }
            // 最多 4 个源并发：真实 LX 源初始化/搜索可能打上游，过多并发会触发限流。
            searchPool = Executors.newFixedThreadPool(minOf(4, maxOf(1, sources.size)), pickerThread("YinliExtPickSearch"))
            pending = groups.size
            hits = 0
            failures = 0
            banner.visibility = View.GONE
            if (!playing) setStatus("", false)
            for (group in groups.values) group.reset()
            for (group in groups.values) {
                val sourceId = group.source.id
                try {
                    searchPool.execute {
                        val result = try {
                            // searchSource 不检查 enabled/extOn/健康度；只返回当前歌曲的匹配候选（已排序）。
                            // init 可能需要网络握手（真实源 4s 内可能超时），单源搜索给 10s。
                            ExtCatalog.searchSource(sourceId, query, 10000) { generation.get() == id && alive() }
                        } catch (t: Throwable) {
                            GlassLog.w("ext picker search ${t.javaClass.simpleName}")
                            ExtSearchResult(error = "搜索失败")
                        }
                        main.post {
                            if (closed || generation.get() != id) return@post
                            group.applyResult(result)
                            hits += result.candidates.size
                            if (result.error.isNotBlank() && result.error != "音源搜索已取消") failures++
                            pending--
                            if (pending <= 0) allDone()
                        }
                    }
                } catch (e: Exception) {
                    group.applyResult(ExtSearchResult(error = "音源不可用"))
                    failures++
                    pending--
                }
            }
            if (pending <= 0) allDone()
        }

        private fun allDone() {
            if (closed) return
            if (hits == 0) {
                bannerText.text = if (groups.isNotEmpty() && failures >= groups.size) {
                    "所有音源均未找到可匹配的版本（音源均失败）"
                } else {
                    "所有音源均未找到可匹配的版本"
                }
                banner.visibility = View.VISIBLE
            }
        }

        private fun retry() {
            if (playing || closed) return
            startSearch()
        }

        // ---------- 播放 ----------

        private fun beginPlay() {
            playing = true
            autoButton.isEnabled = false
            autoButton.alpha = .55f
            autoButton.text = "正在准备…"
            for (group in groups.values) group.setRowsEnabled(false)
        }

        private fun endPlay() {
            if (closed) return
            playing = false
            autoButton.isEnabled = true
            autoButton.alpha = 1f
            autoButton.text = "自动选择最快可用版本"
            for (group in groups.values) group.setRowsEnabled(true)
        }

        private fun pick(candidate: ExtCandidate) {
            if (playing || closed) return
            beginPlay()
            setStatus("正在准备「${candidate.title.take(24)}」…", false)
            val started = SystemClock.elapsedRealtime()
            val alternatives = groups[candidate.sourceId]?.alternatives(candidate).orEmpty()
            if (alternatives.isNotEmpty()) {
                GlassLog.i(
                    "ext picker alternatives source=${candidate.sourceId} primary=${candidate.platform} " +
                        "n=${alternatives.size} platforms=${alternatives.joinToString(",") { it.platform }}",
                )
            }
            try {
                player.execute {
                    val played = try {
                        ExtPlayer.playAny(
                            host.applicationContext, listOf(candidate) + alternatives, quality,
                            { !closed && alive() },
                        ) { message ->
                            if (message.isNotBlank()) main.post { if (!closed && playing) setStatus(message, false) }
                        }
                    } catch (e: Throwable) {
                        GlassLog.w("ext picker play ${e.javaClass.simpleName}")
                        ExtPlayer.Result.Failed("扩展音源替换失败，请稍后重试")
                    }
                    main.post {
                        if (closed) return@post
                        if (played is ExtPlayer.Result.Playing) {
                            GlassLog.i("ext picker played source=${candidate.sourceId} ms=${SystemClock.elapsedRealtime() - started}")
                        }
                        onPlayed(played, candidate)
                    }
                }
            } catch (e: Exception) {
                endPlay()
                setStatus("播放失败：无法启动后台任务", true)
            }
        }

        private fun autoPick() {
            if (playing || closed) return
            beginPlay()
            setStatus("正在通过已启用音源寻找可播放版本…", false)
            val started = SystemClock.elapsedRealtime()
            try {
                player.execute {
                    val result = try {
                        ExtCatalog.searchAndResolve(query, quality, 12000, { !closed && alive() }) { message ->
                            if (message.isNotBlank()) main.post { if (!closed && playing) setStatus(message, false) }
                        }
                    } catch (e: Throwable) {
                        GlassLog.w("ext picker auto ${e.javaClass.simpleName}")
                        ExtPlayResult(error = "扩展音源搜索失败，请稍后重试")
                    }
                    if (closed) return@execute
                    val candidate = result.candidate
                    if (candidate == null) {
                        main.post {
                            if (closed) return@post
                            endPlay()
                            setStatus(result.error.ifBlank { "未找到匹配的可播放音源，请稍后重试或在音璃设置检查音源" }, true)
                        }
                        return@execute
                    }
                    main.post { if (!closed && playing) setStatus("正在准备「${candidate.title.take(24)}」…", false) }
                    val played = try {
                        ExtPlayer.play(host.applicationContext, candidate, quality, { !closed && alive() }) { message ->
                            if (message.isNotBlank()) main.post { if (!closed && playing) setStatus(message, false) }
                        }
                    } catch (e: Throwable) {
                        GlassLog.w("ext picker auto play ${e.javaClass.simpleName}")
                        ExtPlayer.Result.Failed("扩展音源替换失败，请稍后重试")
                    }
                    main.post {
                        if (closed) return@post
                        if (played is ExtPlayer.Result.Playing) {
                            GlassLog.i("ext picker auto played source=${candidate.sourceId} ms=${SystemClock.elapsedRealtime() - started}")
                        }
                        onPlayed(played, candidate)
                    }
                }
            } catch (e: Exception) {
                endPlay()
                setStatus("播放失败：无法启动后台任务", true)
            }
        }

        private fun onPlayed(played: ExtPlayer.Result, candidate: ExtCandidate) {
            when (played) {
                is ExtPlayer.Result.Playing -> {
                    runCatching {
                        Toast.makeText(host, "已用「${played.sourceName.ifBlank { candidate.sourceName }}」替换播放", Toast.LENGTH_SHORT).show()
                    }
                    dismiss()
                }
                is ExtPlayer.Result.Failed -> {
                    endPlay()
                    setStatus("播放失败：${played.message.ifBlank { "请重试或换一条" }}", true)
                }
            }
        }

        private fun setStatus(message: String, error: Boolean) {
            if (closed) return
            if (message.isBlank()) {
                statusView.visibility = View.GONE
                return
            }
            statusView.text = message
            statusView.setTextColor(if (error) red else white)
            statusView.visibility = View.VISIBLE
        }

        // ---------- 视图辅助 ----------

        private fun text(value: String, size: Int, color: Int, weight: Int = 450, lines: Int = 1): TextView = TextView(host).apply {
            text = value
            textSize = size.toFloat()
            setTextColor(color)
            typeface = Typeface.create(Typeface.DEFAULT, weight, false)
            includeFontPadding = false
            gravity = Gravity.CENTER_VERTICAL
            maxLines = lines
            ellipsize = TextUtils.TruncateAt.END
            setLineSpacing(dp(2).toFloat(), 1f)
            if (host.resources.configuration.fontScale > 1.2f) {
                breakStrategy = android.graphics.text.LineBreaker.BREAK_STRATEGY_BALANCED
            }
        }

        private fun round(fill: Int, radius: Int): GradientDrawable = GradientDrawable().apply {
            setColor(fill)
            cornerRadius = dp(radius).toFloat()
        }

        private fun clickable(view: View, action: () -> Unit) {
            view.foreground = RippleDrawable(ColorStateList.valueOf(0x29ffffff), null, round(Color.WHITE, 14))
            view.isClickable = true
            view.setOnClickListener {
                if (!closed) {
                    runCatching(action).onFailure { GlassLog.w("ext picker action ${it.javaClass.simpleName}") }
                }
            }
        }

        private fun clock(ms: Long): String {
            val total = ms.coerceAtLeast(0) / 1000
            return String.format(Locale.ROOT, "%d:%02d", total / 60, total % 60)
        }

        /** 一个音源分组：源名/类型 + 状态 + 最多 5 条候选。 */
        private inner class Group(val source: ExtSource) {
            val container = LinearLayout(host).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(16), dp(12), dp(16), dp(10))
            }
            private val status = text("搜索中…", 12, muted, 500)
            private val rows = LinearLayout(host).apply {
                orientation = LinearLayout.VERTICAL
                visibility = View.GONE
            }
            private val rowViews = ArrayList<View>()
            private var pool: List<ExtCandidate> = emptyList()

            init {
                val header = LinearLayout(host).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                val name = text(source.name.ifBlank { "未命名音源" }, 15, white, 600)
                header.addView(name, LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = dp(8) })
                header.addView(
                    text(source.kind.label, 11, accent, 600).apply {
                        setPadding(dp(8), dp(3), dp(8), dp(3))
                        background = round(alpha(accent, 28), 10)
                    },
                    -2,
                    -2,
                )
                container.addView(header, -1, -2)
                container.addView(status, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(5) })
                container.addView(rows, -1, -2)
            }

            fun reset() {
                rows.removeAllViews()
                rowViews.clear()
                pool = emptyList()
                rows.visibility = View.GONE
                status.text = "搜索中…"
                status.setTextColor(muted)
            }

            fun applyResult(result: ExtSearchResult) {
                rows.removeAllViews()
                rowViews.clear()
                pool = result.pool.ifEmpty { result.candidates }
                val candidates = result.candidates.take(5)
                if (candidates.isEmpty()) {
                    val error = result.error.trim()
                    if (error.isNotEmpty() && error != "音源搜索已取消") {
                        status.text = "失败 · ${error.take(48)}"
                        status.setTextColor(red)
                    } else {
                        status.text = "未找到匹配"
                        status.setTextColor(muted)
                    }
                    rows.visibility = View.GONE
                    return
                }
                status.text = "${result.candidates.size} 个匹配"
                status.setTextColor(accent)
                rows.visibility = View.VISIBLE
                for (candidate in candidates) {
                    val row = buildRow(candidate)
                    rowViews.add(row)
                    rows.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
                }
            }

            private fun buildRow(candidate: ExtCandidate): View {
                val box = LinearLayout(host).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(12), dp(9), dp(10), dp(9))
                    background = round(0x17ffffff, 13)
                    isEnabled = !playing
                    alpha = if (playing) .5f else 1f
                }
                val artists = candidate.artists.filter { it.isNotBlank() }.joinToString(" / ")
                val title = candidate.title.ifBlank { "未知曲目" }
                box.addView(text(if (artists.isEmpty()) title else "$title · $artists", 14, white, 550), -1, -2)
                val bits = ArrayList<String>(2)
                if (candidate.album.isNotBlank()) bits.add(candidate.album)
                if (candidate.ms > 0) bits.add(clock(candidate.ms))
                if (bits.isNotEmpty()) {
                    box.addView(
                        text(bits.joinToString(" · "), 12, dim, 450).apply { setPadding(0, dp(3), 0, 0) },
                        -1,
                        -2,
                    )
                }
                clickable(box) { pick(candidate) }
                return box
            }

            /**
             * Same recording on other platforms of this source. The group only ever
             * contains candidates from one source, so trying these never silently
             * switches the user to a different source.
             */
            fun alternatives(candidate: ExtCandidate): List<ExtCandidate> =
                pool.asSequence()
                    .filter { it.key != candidate.key && ExtSearch.sameRecording(candidate, it) }
                    .distinctBy { it.key }
                    .take(3)
                    .toList()

            fun setRowsEnabled(enabled: Boolean) {
                for (view in rowViews) {
                    view.isEnabled = enabled
                    view.alpha = if (enabled) 1f else .5f
                }
            }
        }
    }
}

private fun pickerThread(name: String) = ThreadFactory { runnable ->
    Thread(runnable, name).apply { isDaemon = true }
}
