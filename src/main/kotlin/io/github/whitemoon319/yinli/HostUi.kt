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
internal fun View.visibleNodes(): Sequence<View> = sequence {
    yield(this@visibleNodes)
    if (this@visibleNodes is ViewGroup) for (i in 0 until childCount) {
        val c = getChildAt(i) ?: continue
        if (c.visibility == View.VISIBLE) yieldAll(c.visibleNodes())
    }
}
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
    private var nativeUntil=0L
    fun nativeOnce() { nativeUntil=SystemClock.uptimeMillis()+3500 }
    fun consumeNative():Boolean {
        val enabled=nativeUntil>SystemClock.uptimeMillis()
        nativeUntil=0
        return enabled
    }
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
    private var shell:HostShell?=null
    private var home:ListeningHome?=null
    private var homeShown=false
    private var configured = false
    private var bypass = !desktop && HostUi.consumeNative()
    var active = false
        private set
    private fun original(node:View):View? {
        val content=act.findViewById<ViewGroup>(android.R.id.content) ?: return null
        var child=node
        while (child.parent!==content) child=child.parent as? View ?: return null
        return child.takeIf { it.isShown && it.width>=content.width*.85f && it.height>=content.height*.8f }
    }
    private val attachPlayer = Runnable {
        if (active && !desktop && !bypass && !Yinli.stopped && Yinli.enabled("player") && player == null && !act.isFinishing) runCatching {
            val native=root.playerPageRoot() ?: return@runCatching
            val controls=native.playerControls() ?: return@runCatching
            if (!controls.play.isShown || !controls.play.isInside(native)) return@runCatching
            val under=original(native) ?: return@runCatching
            if (Yinli.track.cover==null) root.playerCoverBitmap()?.let { Yinli.nativeCover(it) }
            showPlayer(under,NativePlayer(native,controls),null)
        }.onFailure { removePlayer(); GlassLog.e("using QQ player",it) }
    }
    private fun showPlayer(under:View, native:NativePlayer?, opener:View?) {
        val panel=PlayerPanel(act,native,{
            if (native==null) {
                removePlayer()
                openQueue()
            } else {
                val button=native.button("队列")
                if (button==null || !native.available(button) || !button.performClick())
                    Toast.makeText(act,"当前播放模式下无法打开队列",Toast.LENGTH_SHORT).show()
            }
        },{
            if (desktop) removePlayer()
            else if (native?.collapse?.takeIf { native.available(it) }?.performClick()!=true) act.finish()
        },{
            if (!desktop) bypass=true
            removePlayer()
            if (desktop && opener!=null) root.postOnAnimation {
                if (!active || shell!=null || act.isFinishing || act.isDestroyed) return@postOnAnimation
                val destination=swipe?.opener() ?: opener
                if (destination.isShown && destination.isEnabled) {
                    HostUi.nativeOnce()
                    if (runCatching { destination.performClick() }.getOrDefault(false)) return@postOnAnimation
                    HostUi.consumeNative()
                }
                Toast.makeText(act,"请从 QQ 音乐的播放入口打开",Toast.LENGTH_SHORT).show()
            }
        })
        player=panel
        decorations?.stop()
        shell=HostShell(act,under,panel,::removePlayer) { player?.back() }
        shell?.show()
        panel.resumePanel()
        android.util.Log.i("YinliPlayer","attached desktop=$desktop hostHidden=${under.visibility==View.INVISIBLE}")
    }
    private fun openInline(opener:View):Boolean {
        if (!desktop || !active || !Yinli.enabled("player") || !Yinli.enabled("directPlayer") || Yinli.stopped || Yinli.track.key.isEmpty()) return false
        if (player!=null) return true
        hideHome()
        if (Yinli.track.cover==null) root.minibarCoverBitmap()?.let { Yinli.nativeCover(it) }
        val under=original(opener) ?: return false
        return runCatching { showPlayer(under,null,opener);true }.getOrElse {
            removePlayer();GlassLog.e("inline player",it);false
        }
    }
    private val attachHome=Runnable {
        if (active && desktop && !homeShown && shell==null && !act.isFinishing && Yinli.enabled("listeningHome") && !Yinli.stopped) {
            val opener=swipe?.opener() ?: return@Runnable
            val under=original(opener) ?: return@Runnable
            runCatching {
                val routes=io.github.whitemoon319.yinli.glass.GlassNavOverlay.routes(act)
                if (routes.isEmpty()) return@runCatching
                val panel=ListeningHome(act, { hideHome() }, {
                    hideHome();if (!openInline(opener) && opener.isShown) runCatching { opener.performClick() }
                }, {
                    hideHome()
                    openQueue()
                }, routes)
                home=panel
                decorations?.stop()
                shell=HostShell(act,under,panel,::hideHome,::hideHome)
                shell?.show();homeShown=true;panel.resumeHome()
            }.onFailure { hideHome();GlassLog.e("home fallback",it) }
        }
    }
    private fun openQueue() {
        // Restore the QQ subtree first. Its button can be replaced during a skin or layout change.
        root.postOnAnimation {
            if (!active || shell!=null || act.isFinishing || act.isDestroyed) return@postOnAnimation
            val dispatched=runCatching { swipe?.queueButton()?.performClick()==true }.getOrDefault(false)
            if (!dispatched) Toast.makeText(act,"请点迷你播放器右侧的队列按钮",Toast.LENGTH_SHORT).show()
        }
    }
    private fun hideHome() {
        if (home==null) return
        home=null;shell?.close();shell=null
        if (active) decorations?.start()
    }
    private fun back():Boolean {
        player?.let { it.back();return true }
        if (home!=null) { hideHome();return true }
        return false
    }
    private val coverRead = Runnable {
        if (active && !Yinli.stopped && (Yinli.enabled("dynamic") || Yinli.enabled("player"))) runCatching {
            // Structurally locate the native artwork; never overwrite a cover we
            // already resolved ourselves (only fills a missing one).
            if (shell!=null || Yinli.track.cover!=null) return@runCatching
            val image = if (desktop) root.minibarCoverBitmap() else root.playerCoverBitmap(exclude=player)
            if (image != null && Yinli.track.cover == null) Yinli.nativeCover(image)
        }
    }
    fun newSong() {
        if (!active) return
        root.removeCallbacks(coverRead)
        root.postDelayed(coverRead, 320); root.postDelayed(coverRead, 1450)
        player?.refresh(); home?.refresh()
    }
    fun resume() {
        if (active) return
        active = true
        if (!configured) reconfigure() else {
            if (hiddenNav) act.window.insetsController?.hide(WindowInsets.Type.navigationBars())
            if (shell==null) decorations?.start()
            home?.resumeHome()
            if (player != null) player?.resumePanel() else schedulePlayer()
            newSong()
        }
    }
    private fun schedulePlayer() {
        if (desktop && !homeShown && Yinli.enabled("listeningHome")) {
            root.postDelayed(attachHome,500);root.postDelayed(attachHome,1500);root.postDelayed(attachHome,3200)
        }
        if (!desktop && !bypass && Yinli.enabled("player")) {
            root.postDelayed(attachPlayer, 180); root.postDelayed(attachPlayer, 850); root.postDelayed(attachPlayer, 1750)
        }
    }
    fun pause() {
        active = false
        root.removeCallbacks(coverRead); root.removeCallbacks(attachPlayer)
        root.removeCallbacks(attachHome);decorations?.stop(); player?.pausePanel();home?.pauseHome()
    }
    private fun removePlayer() {
        val p = player ?: return
        player = null; p.pausePanel(); shell?.close();shell=null
        if (active && desktop) decorations?.start()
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
        if (!desktop && Yinli.enabled("player") || desktop && (Yinli.enabled("swipeUp") || Yinli.enabled("listeningHome") || (Yinli.enabled("player") && Yinli.enabled("directPlayer")))) {
            act.window.callback?.let { original ->
                swipe = MinibarSwipe(original,root,desktop,::openInline,::back) { shell!=null }.also { act.window.callback = it }
            }
        }
        if (desktop) decorations = Decorations(root).also { it.start() }
        schedulePlayer()
        newSong()
    }
    private fun reset() {
        edge?.close(); edge=null
        root.removeCallbacks(attachPlayer); root.removeCallbacks(coverRead)
        swipe?.let { it.enabled = false; if (act.window.callback === it) act.window.callback = it.native }
        swipe = null
        decorations?.close(); decorations=null
        root.removeCallbacks(attachHome);hideHome();removePlayer()
        if (hiddenNav) act.window.insetsController?.let { it.systemBarsBehavior = previousBehavior; it.show(WindowInsets.Type.navigationBars()) }
        hiddenNav = false
    }
    fun close() { pause(); reset() }
}

/** Leave the original dispatch chain intact until a deliberate vertical drag wins. */
private class MinibarSwipe(val native: Window.Callback, val root: View, val desktop:Boolean,
                           val openInline:(View)->Boolean, val back:()->Boolean, val showing:()->Boolean) : Window.Callback by native {
    override fun dispatchKeyEvent(event: KeyEvent):Boolean {
        if (enabled && event.keyCode==KeyEvent.KEYCODE_BACK && showing()) {
            if (event.action==KeyEvent.ACTION_UP && !event.isCanceled) back()
            return true
        }
        return native.dispatchKeyEvent(event)
    }
    fun opener():View? = findMinibar()?.let(::findMinibarOpen)
    fun queueButton():View? {
        val bar=findMinibar() ?: return null
        return bar.visibleNodes().singleOrNull { v ->
            v.isClickable && v.isEnabled && v.isShown && v.alpha>.5f && v.getGlobalVisibleRect(Rect()) &&
                v.contentDescription?.toString()?.trim() in setOf("播放队列","播放列表","当前播放列表","打开播放队列","打开播放列表")
        }
    }
    var enabled = true
    private var downX = 0f
    private var downY = 0f
    private var candidate: View? = null
    private var claimed = false
    private val hit = Rect()
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (!enabled || !desktop || Yinli.stopped || showing()) return native.dispatchTouchEvent(event)
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            claimed = false; candidate = null
            downX = event.rawX; downY = event.rawY
            val bar = findMinibar()
            if (bar != null && bar.getGlobalVisibleRect(hit) && hit.contains(downX.toInt(),downY.toInt())) candidate = bar
        }
        if (claimed) return true
        val v = candidate
        if (v!=null && event.actionMasked==MotionEvent.ACTION_UP && event.eventTime-event.downTime<350 &&
            abs(event.rawX-downX)<v.dp(8) && abs(event.rawY-downY)<v.dp(8) && Yinli.enabled("player") && Yinli.enabled("directPlayer")) {
            val open=findMinibarOpen(v)
            if (open!=null && open.getGlobalVisibleRect(hit) && hit.contains(downX.toInt(),downY.toInt()) &&
                downX < hit.left+hit.width()*(if (open.width<v.width*.8f) 1f else .70f) && !v.visibleNodes().any { child ->
                    child!==open && child.isClickable && child.width<v.width*.28f && child.getGlobalVisibleRect(hit) && hit.contains(downX.toInt(),downY.toInt())
                } && Yinli.track.key.isNotEmpty()) {
                val cancel=MotionEvent.obtain(event);cancel.action=MotionEvent.ACTION_CANCEL
                try { native.dispatchTouchEvent(cancel) } finally { cancel.recycle() }
                candidate=null
                if (!openInline(open)) open.performClick()
                return true
            }
        }
        if (v != null && event.actionMasked == MotionEvent.ACTION_MOVE) {
            val dx = abs(event.rawX-downX); val dy = downY-event.rawY
            if (event.pointerCount > 1 || event.eventTime - event.downTime > 470 || dx > v.dp(18) && dx > dy || dy < -v.dp(10)) candidate = null
            else if (Yinli.enabled("swipeUp") && dy > v.dp(24) && dy > dx*1.7f) {
                // Only the visible song cell opens NewPlayerActivity. Its outer container
                // may expand the alternate mini player when the native skin changes.
                val open = findMinibarOpen(v)
                if (open != null && open.isShown) {
                    val cancel = MotionEvent.obtain(event); cancel.action = MotionEvent.ACTION_CANCEL
                    try { native.dispatchTouchEvent(cancel) } finally { cancel.recycle() }
                    claimed = true; candidate = null
                    runCatching { if (!openInline(open)) open.performClick() }.onFailure { GlassLog.w("swipe $it") }
                    return true
                }
            }
        }
        return native.dispatchTouchEvent(event)
    }

    /** 按类型/位置找首页 minibar，不依赖混淆资源 ID。 */
    private fun findMinibar(): View? {
        val base = Rect()
        if (!root.getGlobalVisibleRect(base)) return null
        for (v in root.visibleNodes()) {
            if (v.javaClass.simpleName != "MinibarRootLayout") continue
            if (!v.isShown || v.height <= 0 || v.width < root.width * 0.5f) continue
            if (v.height > v.dp(76)) continue
            val r = Rect()
            if (!v.getGlobalVisibleRect(r) || r.width() <= 0) continue
            return v
        }
        return null
    }

    /** 点击 minibar 里覆盖整条歌曲区域的可点击子控件（避开小图标按钮）。 */
    private fun findMinibarOpen(bar: View): View? {
        val base = Rect()
        if (!bar.getGlobalVisibleRect(base)) return null
        // Prefer the active song cell. Its clickable ancestors only expand the minibar.
        val pages=bar.visibleNodes().filter { it.kind.contains("ViewPager") }.filterIsInstance<ViewGroup>()
        val cells=pages.flatMap { pager -> (0 until pager.childCount).asSequence().map { pager.getChildAt(it) } }
            .filter { cell ->
                val rect=Rect()
                cell.isClickable && cell.isEnabled && cell.isShown && cell.getGlobalVisibleRect(rect) &&
                    rect.width()>=base.width()*.40f && rect.height()>=base.height()*.35f
            }.toList()
        if (cells.isNotEmpty()) return cells.singleOrNull()
        var best: View? = null
        var bestArea = 0L
        for (v in bar.visibleNodes()) {
            if (v === bar || !v.isClickable || !v.isShown || !v.isEnabled) continue
            val r = Rect()
            if (!v.getGlobalVisibleRect(r)) continue
            if (r.width() < base.width() * 0.45f || r.height() < base.height() * 0.35f) continue
            val area = r.width().toLong() * r.height()
            if (area > bestArea) {
                bestArea = area
                best = v
            }
        }
        return best
    }
}
