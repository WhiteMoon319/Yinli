package io.github.whitemoon319.yinli

import android.app.Activity
import android.app.Application
import android.app.Dialog
import android.content.res.Configuration
import android.graphics.*
import android.graphics.drawable.BitmapDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.*
import android.widget.*
import io.github.whitemoon319.yinli.glass.GlassNavOverlay
import java.lang.ref.WeakReference
import kotlin.math.abs
import kotlin.math.roundToInt

internal val View.kind get() = javaClass.simpleName
internal val View.density get() = resources.displayMetrics.density
internal fun View.dp(n: Int) = (density * n).roundToInt()
internal fun View.visibleNodes(): Sequence<View> = sequence {
    yield(this@visibleNodes)
    if (this@visibleNodes is HomePanel) return@sequence
    if (this@visibleNodes is ViewGroup) for (i in 0 until childCount) {
        val c = getChildAt(i) ?: continue
        if (c.visibility == View.VISIBLE) yieldAll(c.visibleNodes())
    }
}
internal fun View.nodes(depth: Int = 32): Sequence<View> = sequence {
    // Host cleanup must not treat a song called “直播” or “会员中心” as a native promotion.
    yield(this@nodes)
    if (this@nodes is HomePanel) return@sequence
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

private const val NATIVE_BYPASS_MS = 1500L
private const val NATIVE_TOKEN_MS = 5000L

internal object HostUi : Application.ActivityLifecycleCallbacks {
    private var app: Application? = null
    private var nativeUntil=0L
    private var nativePreferenceUntil=0L
    private var lastActive: WeakReference<Activity>? = null
    fun nativeOnce() { nativeUntil=SystemClock.uptimeMillis()+NATIVE_TOKEN_MS }
    fun consumeNative():Boolean {
        val enabled=nativeUntil>SystemClock.uptimeMillis()
        nativeUntil=0
        return enabled
    }
    fun nativePreferenceOnce() { nativePreferenceUntil=SystemClock.uptimeMillis()+NATIVE_TOKEN_MS }
    fun consumeNativePreference():Boolean {
        val enabled=nativePreferenceUntil>SystemClock.uptimeMillis()
        nativePreferenceUntil=0
        return enabled
    }
    private val pages = HashMap<Activity,Page>()
    private val main = Handler(Looper.getMainLooper())
    private var sheet: QueueStyle? = null
    private var queueRequest = 0L
    fun register(application: Application) {
        if (app === application) return
        app = application
        application.registerActivityLifecycleCallbacks(this)
    }
    @JvmStatic fun bind(act: Activity) {
        if (Yinli.stopped || act.isFinishing || act.isDestroyed || !AdaptivePlayer.nativeHost(act.javaClass.name) &&
            act.javaClass.name != "$QQ.activity.AppStarterActivity" && act.javaClass.name != GlassNavOverlay.DETAIL_ACTIVITY) return
        runCatching { pages.getOrPut(act) { Page(act) }.resume() }.onFailure { GlassLog.w("page attach $it") }
    }
    override fun onActivityResumed(act:Activity) {
        lastActive=WeakReference(act)
        bind(act)
        if (pages.containsKey(act)) Yinli.retry()
    }
    override fun onActivityPaused(act:Activity) { pages[act]?.pause() }
    override fun onActivityDestroyed(act:Activity) {
        if (lastActive?.get()===act) lastActive=null
        pages.remove(act)?.close()
    }
    override fun onActivityCreated(act:Activity,state:Bundle?) = Unit
    override fun onActivityStarted(act:Activity) = Unit
    override fun onActivityStopped(act:Activity) = Unit
    override fun onActivitySaveInstanceState(act:Activity,state:Bundle) = Unit
    fun applyOptions() {
        pages.values.toList().forEach { runCatching { it.reconfigure() }.onFailure { e -> GlassLog.w("refresh $e") } }
        if (!Yinli.enabled("queue")) { queueRequest++; sheet?.close(); sheet = null }
    }
    /** Lightweight extOn/attach-fallback refresh without rebuilding the player panel. */
    fun refreshSourceEntry() {
        pages.values.toList().forEach { runCatching { it.refreshSourceEntry() }.onFailure { e -> GlassLog.w("source entry $e") } }
    }
    fun applyHomeOptions() {
        pages.values.toList().forEach { page -> runCatching { page.applyHomeOptions() }.onFailure { GlassLog.w("home settings $it") } }
    }
    fun navigationChanged() { pages.values.forEach { it.homeChanged() } }
    fun returnToHome(act:Activity)=pages[act]?.returnToHome()==true
    fun trackChanged() { pages.values.forEach { it.newSong() } }
    @JvmStatic fun onQueue(obj: Any?) {
        val dialog = obj as? Dialog ?: return
        if (!Yinli.enabled("queue") || Yinli.stopped) return
        val request = ++queueRequest
        main.postDelayed({
            if (request != queueRequest || !dialog.isShowing || !Yinli.enabled("queue") || Yinli.stopped) return@postDelayed
            runCatching {
                sheet?.close()
                sheet = null
                val v = dialog.javaClass.getDeclaredField("mContentView").apply { isAccessible = true }.get(dialog) as? View ?: return@runCatching
                val root = dialog.javaClass.getDeclaredField("mRootView").apply { isAccessible = true }.get(dialog) as? View
                val panel = listOfNotNull(root,v).firstOrNull { it.height in it.dp(150)..(it.resources.displayMetrics.heightPixels*.95f).toInt() && it.width > it.dp(190) } ?: v
                // Prefer the Activity that owns the dialog; HashMap order of
                // active pages is not a reliable "current page" when two
                // activities overlap. Only fall back to an active Page when the
                // owner cannot be resolved (module attached after resume).
                val dialogActivity = activityOf(dialog.context) ?: runCatching { dialog.ownerActivity }.getOrNull()
                val owner = dialogActivity?.let { runCatching { it.window?.decorView }.getOrNull() }
                    ?: lastActive?.get()?.let { act -> pages[act]?.root }
                    ?: pages.values.lastOrNull { it.active }?.root
                val style = QueueStyle(panel, owner) { closed -> if (sheet === closed) sheet = null }
                sheet = style
                try {
                    style.apply()
                } catch (t: Throwable) {
                    if (sheet === style) sheet = null
                    runCatching { style.close() }
                    throw t
                }
            }.onFailure { GlassLog.w("queue style $it") }
        },100)
    }
    fun close() {
        app?.unregisterActivityLifecycleCallbacks(this); app = null
        nativeUntil=0; nativePreferenceUntil=0; lastActive=null; queueRequest++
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
    private val detail=if (act.javaClass.name==GlassNavOverlay.DETAIL_ACTIVITY) GlassNavOverlay.Detail(act) else null
    private val withMinibar=desktop || detail!=null
    private var edge:GestureNavigation? = null
    private var hiddenNav = false
    private var previousBehavior = 0
    private var swipe: MinibarSwipe? = null
    private var player: PlayerPanel? = null
    private var nativeSource: NativeSourceEntry? = null
    private var decorations: Decorations? = null
    private var shell:HostShell?=null
    private var home:HomeFeed?=null
    private var configured = false
    private val nativeSession = NativePlayerSession(
        now = { SystemClock.uptimeMillis() },
        consumePreference = { !withMinibar && HostUi.consumeNativePreference() },
        consumeTransient = { !withMinibar && HostUi.consumeNative() },
        windowMs = NATIVE_BYPASS_MS,
    )
    private var attachFailed = false
    private var attachAttempts = 0
    private var attachRetryRound = 0
    var active = false
        private set
    private fun original(node:View):View? {
        val content=act.findViewById<ViewGroup>(android.R.id.content) ?: return null
        var child=node
        while (child.parent!==content) child=child.parent as? View ?: return null
        return child.takeIf { it.isShown && it.width>=content.width*.85f && it.height>=content.height*.8f }
    }
    private val attachPlayer: Runnable = Runnable {
        if (active && !withMinibar && !nativeSession.bypassing() && !Yinli.stopped && Yinli.enabled("player") && player == null && !act.isFinishing) {
            attachAttempts++
            val attached = runCatching {
                val native=root.playerPageRoot() ?: return@runCatching false
                val controls=native.playerControls() ?: return@runCatching false
                if (!controls.play.isShown || !controls.play.isInside(native)) return@runCatching false
                val under=original(native) ?: return@runCatching false
                if (!Yinli.track.hasArtwork) root.playerCoverBitmap()?.let { Yinli.nativeCover(it) }
                showPlayer(under,NativePlayer(native,controls),null)
                true
            }.onFailure {
                attachFailed = true
                removePlayer()
                updateNativeSource()
                GlassLog.e("using QQ player",it)
            }.getOrDefault(false)
            // Three scheduled probes cover slow page inflation. If all returned
            // null without throwing, still expose the native source entry.
            if (!attached && attachAttempts >= 3) {
                if (!attachFailed) {
                    attachFailed = true
                    updateNativeSource()
                }
                GlassLog.w("using QQ player after $attachAttempts attempts")
                if (attachRetryRound < 3 && !withMinibar && !nativeSession.bypassing() && Yinli.enabled("player")) {
                    attachRetryRound++
                    root.removeCallbacks(attachRetry)
                    root.postDelayed(attachRetry, 2000L * attachRetryRound)
                }
            }
        }
    }
    /** Bounded retries for pages whose native controls inflate after the initial probes. */
    private val attachRetry: Runnable = Runnable {
        if (!active || player != null || withMinibar || nativeSession.bypassing() || !Yinli.enabled("player")) return@Runnable
        attachFailed = false
        attachAttempts = 0
        root.removeCallbacks(attachPlayer)
        root.postDelayed(attachPlayer, 0)
        root.postDelayed(attachPlayer, 650)
        root.postDelayed(attachPlayer, 1500)
    }
    /** Let QQ's native player settle, then reattach Yinli's player page. */
    private val clearBypass = Runnable {
        if (!active || player != null || !nativeSession.clearIfExpired()) return@Runnable
        GlassLog.i("player bypass cleared")
        schedulePlayer()
    }
    private fun showPlayer(under:View, native:NativePlayer?, opener:View?) {
        if (withMinibar) {
            nativeSession.chooseYinli()
        }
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
            if (withMinibar) removePlayer()
            else if (native?.collapse?.takeIf { native.available(it) }?.performClick()!=true) act.finish()
        },{
            if (!withMinibar) {
                nativeSession.chooseNative()
            }
            removePlayer()
            if (withMinibar && opener!=null) root.postOnAnimation {
                if (!active || shell!=null || act.isFinishing || act.isDestroyed) return@postOnAnimation
                val destination=swipe?.opener() ?: opener
                if (destination.isShown && destination.isEnabled) {
                    HostUi.nativePreferenceOnce()
                    if (runCatching { destination.performClick() }.getOrDefault(false)) return@postOnAnimation
                    HostUi.consumeNativePreference()
                }
                Toast.makeText(act,"请从 QQ 音乐的播放入口打开",Toast.LENGTH_SHORT).show()
            }
        })
        player=panel
        decorations?.stop();home?.hold()
        shell=HostShell(act,under,panel,::removePlayer) { player?.back() }
        shell?.show()
        panel.resumePanel()
        attachFailed = false
        attachAttempts = 0
        attachRetryRound = 0
        updateNativeSource()
        android.util.Log.i("YinliPlayer","attached desktop=$desktop hostHidden=${under.visibility==View.GONE}")
    }
    private fun openInline(opener:View):Boolean {
        if (!withMinibar || !active || !Yinli.enabled("player") || !Yinli.enabled("directPlayer") || Yinli.stopped || Yinli.track.key.isEmpty()) return false
        if (player!=null) return true
        if (!Yinli.track.hasArtwork) root.minibarCoverBitmap()?.let { Yinli.nativeCover(it) }
        val under=original(opener) ?: return false
        return runCatching { showPlayer(under,null,opener);true }.getOrElse {
            removePlayer();GlassLog.e("inline player",it);false
        }
    }
    fun homeChanged() { home?.navigationChanged() }
    fun applyHomeOptions() {
        if (!desktop) return
        if (!Yinli.enabled("homePanel")) { home?.close();home=null }
        if (!active) return
        syncSwipe()
        if (shell==null) { startHome();homeChanged() }
    }
    fun returnToHome()=active && shell==null && home?.returnToHome()==true
    private fun startHome() {
        if (!desktop || !active || shell!=null || !Yinli.enabled("homePanel") || Yinli.stopped) return
        if (home==null) home=HomeFeed(root) {
            if (!active || shell!=null || Yinli.stopped) null else GlassNavOverlay.homeNav(act)
        }.also { it.glassTop={ GlassNavOverlay.glassTop(act) } }
        home?.start()
    }
    private fun openQueue() {
        // Restore the QQ subtree first. Its button can be replaced during a skin or layout change.
        root.postOnAnimation {
            if (!active || shell!=null || act.isFinishing || act.isDestroyed) return@postOnAnimation
            val dispatched=runCatching { swipe?.queueButton()?.performClick()==true }.getOrDefault(false)
            if (!dispatched) Toast.makeText(act,"请点迷你播放器右侧的队列按钮",Toast.LENGTH_SHORT).show()
        }
    }
    private fun back():Boolean {
        player?.let { it.back();return true }
        return false
    }

    /** Native player pages get the same source entry even when Yinli's own player panel is off. */
    private fun updateNativeSource() {
        val nativePage = AdaptivePlayer.nativeHost(act.javaClass.name)
        // ExtPicker matches on Track.title; hostTitle is only a display
        // fallback for the native page, not a usable search key.
        val hasTitle = Yinli.track.title.isNotBlank()
        val sourcesAvailable = runCatching { ExtCatalog.enabled() }.getOrDefault(false)
        val nativeVisible = NativeSourceRules.visible(
            active = active,
            withMinibar = withMinibar,
            nativePage = nativePage,
            stopped = Yinli.stopped,
            extOn = Yinli.enabled(ExtKeys.ON),
            sourcesAvailable = sourcesAvailable,
            hasTitle = hasTitle,
            player = player != null,
            shell = shell != null,
            playerEnabled = Yinli.enabled("player"),
            bypass = nativeSession.bypassing(),
            attachFailed = attachFailed,
        )
        if (!nativeVisible) {
            nativeSource?.hide()
            return
        }
        val content = act.findViewById<View>(android.R.id.content) as? FrameLayout ?: run {
            nativeSource?.hide()
            return
        }
        val entry = nativeSource ?: NativeSourceEntry(act, content) {
            val track = Yinli.track
            // ExtPicker.open validates the title and extension state and gives
            // the user a short message if the song metadata is incomplete.
            if (!Yinli.stopped && Yinli.enabled(ExtKeys.ON) &&
                runCatching { ExtCatalog.enabled() }.getOrDefault(false)) ExtPicker.open(act, track)
        }.also { nativeSource = it }
        entry.show(Yinli.track)
    }
    fun refreshSourceEntry() {
        if (!active) return
        player?.refreshSourceEntry()
        updateNativeSource()
    }
    private val coverRead = Runnable {
        if (active && !Yinli.stopped && (Yinli.enabled("dynamic") || Yinli.enabled("player"))) runCatching {
            // Structurally locate the native artwork; never overwrite a cover we
            // already resolved ourselves (only fills a missing one).
            if (shell!=null || Yinli.track.hasArtwork) return@runCatching
            val image = if (withMinibar) root.minibarCoverBitmap() else root.playerCoverBitmap(exclude=player)
            if (image != null && !Yinli.track.hasArtwork) Yinli.nativeCover(image)
        }
    }
    fun newSong() {
        if (!active) return
        root.removeCallbacks(coverRead)
        root.postDelayed(coverRead, 320); root.postDelayed(coverRead, 1450)
        player?.refresh()
        updateNativeSource()
        if (attachFailed && attachRetryRound < 3 && !withMinibar && !nativeSession.bypassing() && Yinli.enabled("player")) {
            attachRetryRound++
            root.removeCallbacks(attachRetry)
            root.postDelayed(attachRetry, 0)
        }
    }
    fun resume() {
        // A singleTop instance may still own a paused panel, or get another bind
        // while active. Restore QQ's subtree before either resume path can use it.
        nativeSession.resume {
            root.removeCallbacks(clearBypass)
            root.removeCallbacks(attachPlayer)
            root.removeCallbacks(attachRetry)
            if (player != null) removePlayer() else if (active) updateNativeSource()
        }
        if (active) return
        attachRetryRound = 0
        active = true
        if (!configured) reconfigure() else {
            syncSwipe();detail?.start()
            if (hiddenNav) act.window.insetsController?.hide(WindowInsets.Type.navigationBars())
            if (shell==null) decorations?.start()
            if (player != null) player?.resumePanel() else schedulePlayer()
            newSong()
        }
    }
    private fun schedulePlayer() {
        startHome()
        val tryPlayer = !withMinibar && !nativeSession.bypassing() && Yinli.enabled("player")
        if (tryPlayer) {
            attachFailed = false
            attachAttempts = 0
        }
        updateNativeSource()
        if (nativeSession.isTransient()) {
            root.removeCallbacks(clearBypass)
            root.postDelayed(clearBypass, nativeSession.remaining())
        }
        if (tryPlayer) {
            root.postDelayed(attachPlayer, 180); root.postDelayed(attachPlayer, 850); root.postDelayed(attachPlayer, 1750)
        }
    }
    fun pause() {
        active = false
        root.removeCallbacks(coverRead); root.removeCallbacks(attachPlayer); root.removeCallbacks(clearBypass); root.removeCallbacks(attachRetry)
        home?.hold();decorations?.stop();detail?.pause();player?.pausePanel()
        nativeSource?.hide()
    }
    private fun removePlayer() {
        val p = player ?: return
        player = null; p.pausePanel(); shell?.close();shell=null
        root.removeCallbacks(attachPlayer)
        root.removeCallbacks(attachRetry)
        if (active && desktop && configured) { decorations?.start();startHome() }
        if (configured) updateNativeSource()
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
        syncSwipe()
        detail?.start()
        if (desktop) decorations = Decorations(root).also { it.start() }
        schedulePlayer()
        newSong()
    }
    private fun syncSwipe() {
        if (!withMinibar && Yinli.enabled("player") || withMinibar && (desktop && Yinli.enabled("homePanel") || Yinli.enabled("swipeUp") || (Yinli.enabled("player") && Yinli.enabled("directPlayer")))) {
            if (swipe!=null) return
            act.window.callback?.let { original ->
                swipe = MinibarSwipe(original,root,withMinibar,::openInline,::back,{ home?.cancelShortcut() }) { shell!=null }.also { act.window.callback = it }
            }
        } else removeSwipe()
    }
    private fun removeSwipe() {
        swipe?.let { it.enabled=false; if (act.window.callback===it) act.window.callback=it.native }
        swipe=null
    }
    private fun reset() {
        configured=false
        attachFailed=false
        attachAttempts=0
        attachRetryRound=0
        root.removeCallbacks(clearBypass)
        root.removeCallbacks(attachRetry)
        nativeSource?.close(); nativeSource=null
        home?.close();home=null
        detail?.close()
        edge?.close(); edge=null
        root.removeCallbacks(attachPlayer); root.removeCallbacks(coverRead)
        removeSwipe()
        decorations?.close(); decorations=null
        removePlayer()
        if (hiddenNav) act.window.insetsController?.let { it.systemBarsBehavior = previousBehavior; it.show(WindowInsets.Type.navigationBars()) }
        hiddenNav = false
    }
    fun close() { pause(); reset() }
}

/** Leave the original dispatch chain intact until a deliberate vertical drag wins. */
private class MinibarSwipe(val native: Window.Callback, val root: View, val withMinibar:Boolean,
                           val openInline:(View)->Boolean, val back:()->Boolean, val cancelShortcut:()->Unit,
                           val showing:()->Boolean) : Window.Callback by native {
    override fun onWindowFocusChanged(hasFocus:Boolean) {
        if (enabled && !hasFocus) cancelShortcut()
        native.onWindowFocusChanged(hasFocus)
    }
    override fun dispatchKeyEvent(event: KeyEvent):Boolean {
        if (enabled && event.action==KeyEvent.ACTION_DOWN) cancelShortcut()
        if (enabled && event.keyCode==KeyEvent.KEYCODE_BACK && showing()) {
            if (event.action==KeyEvent.ACTION_UP && !event.isCanceled) back()
            return true
        }
        return native.dispatchKeyEvent(event)
    }
    fun opener():View? = findMinibar()?.let(::findMinibarOpen)
    fun queueButton():View? = findMinibar()?.let(::findMinibarQueue)
    var enabled = true
    private var downX = 0f
    private var downY = 0f
    private var candidate: View? = null
    private var claimed = false
    private val hit = Rect()
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (!enabled || !withMinibar || Yinli.stopped || showing()) return native.dispatchTouchEvent(event)
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            cancelShortcut()
            if (!Yinli.enabled("swipeUp") && !(Yinli.enabled("player") && Yinli.enabled("directPlayer")))
                return native.dispatchTouchEvent(event)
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
}
