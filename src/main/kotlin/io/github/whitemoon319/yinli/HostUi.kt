package io.github.whitemoon319.yinli

import android.app.Activity
import android.app.Application
import android.app.Dialog
import android.content.Context
import android.content.res.Configuration
import android.graphics.*
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.*
import android.widget.*
import java.lang.ref.WeakReference
import java.util.WeakHashMap
import kotlin.math.abs
import kotlin.math.roundToInt

internal val View.kind get() = javaClass.simpleName
internal val View.density get() = resources.displayMetrics.density
internal fun View.dp(n: Int) = (density * n).roundToInt()
private val resourceIds = HashMap<String,Int>()
internal fun View.hostId(name: String): Int = resourceIds.getOrPut(name) { resources.getIdentifier(name,"id", QQ) }
internal fun View.child(name: String): View? = hostId(name).takeIf { it > 0 }?.let { findViewById(it) }
/** 按资源 ID 查找；宿主改混淆名时回退到按控件类型/位置的结构查找。 */
internal fun View.playerChild(id: String, fallback: (View) -> View? = { null }): View? =
    child(id) ?: runCatching { fallback(this) }.getOrNull()
internal fun View.visibleNodes(): Sequence<View> = sequence {
    yield(this@visibleNodes)
    if (this@visibleNodes is ViewGroup) for (i in 0 until childCount) {
        val c = getChildAt(i) ?: continue
        if (c.visibility == View.VISIBLE) yieldAll(c.visibleNodes())
    }
}
/**
 * 播放页底部控制栏：按结构重建（不依赖混淆资源 ID）。
 * 找到播放动画（LottieAnimationView）所在的容器，取其内 5 个可点击控件的横向顺序
 * 循环 / 上一首 / 播放 / 下一首 / 队列。找不到时返回空列表，调用方回退到资源 ID。
 */
internal fun View.playerControlBar(): List<View> = runCatching {
    val nodes = visibleNodes().toList()
    val anim = nodes.firstOrNull { it.javaClass.name.contains("LottieAnimationView") && it.isShown }
        ?: return@runCatching emptyList()
    var bar: ViewGroup? = anim.parent as? ViewGroup
    while (bar != null) {
        // 同一横坐标取最内层的可点击控件（外层容器也带 clickable）。
        val byLeft = LinkedHashMap<Int, View>()
        for (v in bar.visibleNodes()) {
            if (v === bar || !v.isShown || !v.isClickable || v.width <= 0) continue
            byLeft[v.left] = v
        }
        val items = byLeft.entries.sortedBy { it.key }.map { it.value }
        if (items.size == 5) return@runCatching items
        bar = bar.parent as? ViewGroup
    }
    emptyList()
}.getOrElse { emptyList() }
internal fun View.nodes(depth: Int = 32): Sequence<View> = sequence {
    yield(this@nodes)
    if (this@nodes is ViewGroup && depth > 0) for (i in 0 until childCount) {
        val child = getChildAt(i) ?: continue
        if (child.visibility == View.VISIBLE) yieldAll(child.nodes(depth - 1))
    }
}
internal fun mix(a: Int,b: Int,f: Float) = Color.rgb((Color.red(a)*(1-f)+Color.red(b)*f).roundToInt(),
    (Color.green(a)*(1-f)+Color.green(b)*f).roundToInt(), (Color.blue(a)*(1-f)+Color.blue(b)*f).roundToInt())
internal fun alpha(color: Int, a: Int) = (color and 0xffffff) or (a.coerceIn(0,255) shl 24)
internal fun View.dark() = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
internal fun View.rounded(r: Float) = object : ViewOutlineProvider() {
    override fun getOutline(view: View, out: Outline) = out.setRoundRect(0,0, view.width,view.height, r.coerceAtMost(minOf(view.width,view.height) * .5f))
}
internal fun View.bitmapFromImage(): Bitmap? {
    val drawable = (this as? ImageView)?.drawable ?: return null
    val bitmap = runCatching { javaClass.getMethod("getBitmap").invoke(this) as? Bitmap }.getOrNull()
        ?: (drawable as? BitmapDrawable)?.bitmap ?: runCatching {
        drawable.javaClass.getMethod("getBitmap").invoke(drawable) as? Bitmap
    }.getOrNull()
    if (bitmap != null && !bitmap.isRecycled && bitmap.width > 36) return bitmap
    if (width < 40 || height < 40 || drawable.intrinsicWidth < 32 || drawable.bounds.isEmpty) return null
    return runCatching {
        val size = width.coerceIn(64,720)
        Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888).also { b ->
            val bounds = drawable.bounds
            Canvas(b).apply { scale(size.toFloat()/bounds.width(),size.toFloat()/bounds.height()); translate(-bounds.left.toFloat(),-bounds.top.toFloat()); drawable.draw(this) }
        }
    }.getOrNull()
}

internal object HostUi : Application.ActivityLifecycleCallbacks {
    private var app: Application? = null
    private val pages = HashMap<Activity,Page>()
    private val main = Handler(Looper.getMainLooper())
    private var sheet: QueueStyle? = null
    fun register(application: Application) {
        if (app === application) return
        app = application
        application.registerActivityLifecycleCallbacks(this)
    }
    @JvmStatic fun bind(act: Activity) {
        if (Yinli.stopped || act.isFinishing || act.isDestroyed || act.javaClass.name !in listOf("$QQ.activity.AppStarterActivity", "$QQ.business.playernew.view.NewPlayerActivity")) return
        runCatching { pages.getOrPut(act) { Page(act) }.resume() }.onFailure { GlassLog.w("page attach $it") }
    }
    override fun onActivityResumed(act:Activity) {
        bind(act)
        if (pages.containsKey(act)) Yinli.retry()
    }
    override fun onActivityPaused(act:Activity) { pages[act]?.pause() }
    override fun onActivityDestroyed(act:Activity) { pages.remove(act)?.close() }
    override fun onActivityCreated(act:Activity,state:Bundle?) = Unit
    override fun onActivityStarted(act:Activity) = Unit
    override fun onActivityStopped(act:Activity) = Unit
    override fun onActivitySaveInstanceState(act:Activity,state:Bundle) = Unit
    fun applyOptions() {
        pages.values.toList().forEach { runCatching { it.reconfigure() }.onFailure { e -> GlassLog.w("refresh $e") } }
        if (!Yinli.enabled("queue")) { sheet?.close(); sheet = null }
    }
    fun trackChanged() { pages.values.forEach { it.newSong() } }
    @JvmStatic fun onQueue(obj: Any?) {
        val dialog = obj as? Dialog ?: return
        if (!Yinli.enabled("queue") || Yinli.stopped) return
        main.postDelayed({
            if (!dialog.isShowing || !Yinli.enabled("queue") || Yinli.stopped) return@postDelayed
            runCatching {
                sheet?.close()
                val v = dialog.javaClass.getDeclaredField("mContentView").apply { isAccessible = true }.get(dialog) as? View ?: return@runCatching
                val root = dialog.javaClass.getDeclaredField("mRootView").apply { isAccessible = true }.get(dialog) as? View
                val panel = listOfNotNull(root,v).firstOrNull { it.height in it.dp(150)..(it.resources.displayMetrics.heightPixels*.95f).toInt() && it.width > it.dp(190) } ?: v
                val owner = pages.values.lastOrNull { it.active }?.root
                sheet = QueueStyle(panel, owner) { sheet = null }.also { it.apply() }
            }.onFailure { GlassLog.w("queue style $it") }
        },100)
    }
    fun close() {
        app?.unregisterActivityLifecycleCallbacks(this); app = null
        main.removeCallbacksAndMessages(null)
        pages.values.forEach { runCatching { it.close() } }; pages.clear()
        sheet?.close(); sheet=null
    }
    fun scrollUp(root: View) {
        runCatching {
            val rect = Rect()
            val item = root.nodes().filter { it is ViewGroup && it.height > root.height*.3f && it.width >= root.width*.6f && it.getGlobalVisibleRect(rect) && rect.width() > root.width*.55f && it.canScrollVertically(-1) }
                .maxByOrNull { it.width * it.height } ?: return
            when (item) {
                is AbsListView -> item.setSelection(0)
                is ScrollView -> item.smoothScrollTo(0,0)
                else -> runCatching { item.javaClass.getMethod("scrollToPosition",Int::class.javaPrimitiveType).invoke(item,0) }.getOrElse { item.scrollTo(0,0) }
            }
            GlassLog.i("scroll to top ${item.kind}")
        }.onFailure { GlassLog.w("scroll $it") }
    }
}

private class Page(private val act: Activity) {
    val root = act.window.decorView
    private val desktop = act.javaClass.name.endsWith(".AppStarterActivity")
    private var edge:GestureNavigation? = null
    private var hiddenNav = false
    private var previousBehavior = 0
    private var swipe: MinibarSwipe? = null
    private var player: PlayerPanel? = null
    private var decorations: Decorations? = null
    private var configured = false
    private var bypass = false
    var active = false
        private set
    private val attachPlayer = Runnable {
        if (active && !desktop && !bypass && !Yinli.stopped && Yinli.enabled("player") && player == null && !act.isFinishing) runCatching {
            val content = act.findViewById<ViewGroup>(android.R.id.content) ?: return@runCatching
            val play = root.child("aec") ?: root.playerControlBar().getOrNull(2) ?: return@runCatching
            if (!play.isShown || root.width > root.height) return@runCatching
            val panel = PlayerPanel(act) { bypass = true; removePlayer() }
            player = panel
            content.addView(panel, ViewGroup.LayoutParams(-1,-1))
            panel.resumePanel()
            Yinli.requestCurrent()
            GlassLog.i("player attached ${play.kind}")
        }.onFailure { removePlayer(); GlassLog.e("using QQ player",it) }
    }
    private val coverRead = Runnable {
        if (active && !Yinli.stopped && (Yinli.enabled("dynamic") || Yinli.enabled("player"))) runCatching {
            val original = if (desktop) root.child("hg7") else root.child("v4")
            val image = original?.bitmapFromImage() ?: root.child(if (desktop) "hg1" else "i84")?.bitmapFromImage()
            if (image != null && (Yinli.track.cover == null || image.width > (Yinli.track.cover?.width ?: 0))) Yinli.nativeCover(image)
        }
    }
    fun newSong() {
        if (!active) return
        root.removeCallbacks(coverRead)
        root.postDelayed(coverRead, 320); root.postDelayed(coverRead, 1450)
        player?.refresh()
    }
    fun resume() {
        if (active) return
        active = true
        if (!configured) reconfigure() else {
            if (hiddenNav) act.window.insetsController?.hide(WindowInsets.Type.navigationBars())
            decorations?.start()
            if (player != null) player?.resumePanel() else schedulePlayer()
            newSong()
        }
    }
    private fun schedulePlayer() {
        if (!desktop && !bypass && Yinli.enabled("player")) {
            root.postDelayed(attachPlayer, 180); root.postDelayed(attachPlayer, 850)
        }
    }
    fun pause() {
        active = false
        root.removeCallbacks(coverRead); root.removeCallbacks(attachPlayer)
        decorations?.stop(); player?.pausePanel()
    }
    private fun removePlayer() {
        val p = player ?: return
        player = null; p.pausePanel(); (p.parent as? ViewGroup)?.removeView(p)
    }
    fun reconfigure() {
        reset(); configured = active
        if (!active) return
        val ctl = act.window.insetsController
        if (Yinli.enabled("edge") && !Yinli.enabled("immersive")) edge=GestureNavigation(act).also { it.start() }
        if (Yinli.enabled("immersive") && ctl != null && root.rootWindowInsets?.isVisible(WindowInsets.Type.navigationBars()) != false) {
            previousBehavior = ctl.systemBarsBehavior
            ctl.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            ctl.hide(WindowInsets.Type.navigationBars()); hiddenNav = true
        }
        if (desktop) {
            if (Yinli.enabled("swipeUp")) act.window.callback?.let { original ->
                swipe = MinibarSwipe(original, root).also { act.window.callback = it }
            }
            decorations = Decorations(root).also { it.start() }
        } else { bypass = false; schedulePlayer() }
        newSong()
    }
    private fun reset() {
        edge?.close(); edge=null
        root.removeCallbacks(attachPlayer); root.removeCallbacks(coverRead)
        swipe?.let { it.enabled = false; if (act.window.callback === it) act.window.callback = it.native }
        swipe = null
        decorations?.close(); decorations=null
        removePlayer()
        if (hiddenNav) act.window.insetsController?.let { it.systemBarsBehavior = previousBehavior; it.show(WindowInsets.Type.navigationBars()) }
        hiddenNav = false
    }
    fun close() { pause(); reset() }
}

/** Leave the original dispatch chain intact until a deliberate vertical drag wins. */
private class MinibarSwipe(val native: Window.Callback, val root: View) : Window.Callback by native {
    var enabled = true
    private var downX = 0f
    private var downY = 0f
    private var candidate: View? = null
    private var claimed = false
    private val hit = Rect()
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (!enabled || Yinli.stopped) return native.dispatchTouchEvent(event)
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            claimed = false; candidate = null
            downX = event.rawX; downY = event.rawY
            val bar = root.child("g0d")
            if (bar != null && bar.kind == "MinibarRootLayout" && bar.height <= bar.dp(76) && bar.getGlobalVisibleRect(hit) && hit.contains(downX.toInt(),downY.toInt())) candidate = bar
        }
        if (claimed) return true
        val v = candidate
        if (v != null && event.actionMasked == MotionEvent.ACTION_MOVE) {
            val dx = abs(event.rawX-downX); val dy = downY-event.rawY
            if (event.pointerCount > 1 || event.eventTime - event.downTime > 470 || dx > v.dp(18) && dx > dy || dy < -v.dp(10)) candidate = null
            else if (dy > v.dp(24) && dy > dx*1.7f) {
                // Only the visible song cell opens NewPlayerActivity. Its outer container
                // may expand the alternate mini player when the native skin changes.
                val pager=v.child("hg0") as? ViewGroup
                val open = pager?.let { group -> (0 until group.childCount).map { group.getChildAt(it) }
                    .firstOrNull { page -> page.isClickable && page.isShown && page.getGlobalVisibleRect(hit) && hit.width()>group.width*.45f } }
                    ?: v.child("hg3")?.takeIf { it.isClickable } ?: v.child("hg_")?.takeIf { it.isClickable }
                if (open != null && open.isShown) {
                    val cancel = MotionEvent.obtain(event); cancel.action = MotionEvent.ACTION_CANCEL
                    try { native.dispatchTouchEvent(cancel) } finally { cancel.recycle() }
                    claimed = true; candidate = null
                    runCatching { GlassLog.i("swipe open ${open.kind} ${open.performClick()}") }.onFailure { GlassLog.w("swipe $it") }
                    return true
                }
            }
        }
        return native.dispatchTouchEvent(event)
    }
}
