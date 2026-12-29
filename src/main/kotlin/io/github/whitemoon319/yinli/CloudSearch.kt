package io.github.whitemoon319.yinli

import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.LinearLayout
import java.lang.ref.WeakReference
import java.util.WeakHashMap
import java.util.concurrent.Executors
import java.util.concurrent.Future

/** Main-process bridge for the two QQ Music 21.0.7.8 single-song layouts. */
internal object CloudSearch {
    private val ui=Handler(Looper.getMainLooper())
    private val workers=Executors.newFixedThreadPool(2) { Thread(it,"YinliCatalog").apply { isDaemon=true } }
    private val sessions=WeakHashMap<Any,Session>()
    private val bindings=WeakHashMap<LinearLayout,String>()
    private fun enabled()=!Yinli.stopped && Yinli.enabled(CatalogSearch.OPT)
    private fun safely(block:()->Unit) {
        try { block() } catch(t:Throwable) { GlassLog.w("search UI ${t.javaClass.simpleName}") }
    }
    private fun query(loader:ClassLoader):String {
        val type=loader.loadClass("com.tencent.qqmusic.fragment.search.h6")
        val controller=type.getMethod("K0").invoke(null)
        return (type.getMethod("w0").invoke(controller) as? String).orEmpty().trim()
    }
    private fun list(owner:Any,modern:Boolean):ViewGroup? {
        val type=owner.javaClass
        if(modern) return type.getMethod("O3").invoke(owner) as? ViewGroup
        val base=type.classLoader!!.loadClass("com.tencent.qqmusic.fragment.SearchBaseListFragment")
        return base.getDeclaredField("b").apply { isAccessible=true }.get(owner) as? android.widget.ListView
    }
    private fun model(loader:ClassLoader)=SearchModel(
        loader.loadClass("com.tencent.qqmusic.business.online.response.gson.SearchResultItemSongGson"),
        loader.loadClass("com.tencent.qqmusic.business.song.gson.k"),loader.loadClass("com.tencent.qqmusic.business.song.gson.c"))
    @JvmStatic fun response(owner:Any,response:Any,page:Int,modern:Boolean) {
        if(!enabled() || page !in 0..19) return
        val loader=owner.javaClass.classLoader ?: return
        val term=query(loader)
        if(term.isEmpty() || term.length>150) { reset(owner);return }
        val body=response.javaClass.getField("body").get(response) ?: run { reset(owner);return }
        val items=(body.javaClass.getField("itemSong").get(body) as? List<*>)?.take(60).orEmpty()
        ui.post { safely {
            if(!enabled() || query(loader)!=term) return@safely
            val host=list(owner,modern) ?: return@safely
            if(host.context.packageManager.getPackageInfo(QQ,0).versionName!=ServiceProbe.VERSION) return@safely
            var session=sessions[owner]
            if(session==null || session.closed || session.term!=term || session.list.get()!==host || page==0) {
                session?.close()
                if(items.isEmpty()) { sessions.remove(owner);return@safely }
                if(Yinli.enabled(CatalogPlayer.ALLOW)) CatalogPlayer.warm(host.context.applicationContext)
                session=Session(host,loader,term,model(loader),WeakReference(owner));sessions[owner]=session;session.watch()
            }
            val native=session.model
            val converted=items.filterNotNull().mapNotNull { runCatching { native.read(it) }.getOrNull() }
            session.page(page,converted)
        } }
    }
    @JvmStatic fun reset(owner:Any) {
        if(Looper.myLooper()==Looper.getMainLooper()) safely { sessions.remove(owner)?.close() }
        else ui.post { safely { sessions.remove(owner)?.close() } }
    }
    @JvmStatic fun bind(row:LinearLayout,item:Any?) {
        if(Looper.myLooper()!=Looper.getMainLooper() || !enabled()) return
        bindings.remove(row)
        if(sessions.isNotEmpty()) sessions.values.toList().forEach { it.rebound(row) }
        if(item==null) return
        val id=item.javaClass.getField("id").getLong(item)
        val key=if(id>0) "qq:$id" else (item.javaClass.getField("mid").get(item) as? String)?.takeIf { it.isNotBlank() }?.let { "mid:$it" } ?: return
        bindings[row]=key
        sessions.values.firstOrNull { row.isInside(it.list.get()) }?.schedule()
    }
    fun clear(shutdown:Boolean=false) {
        sessions.values.toList().forEach { safely { it.close() } };sessions.clear()
        bindings.clear()
        CatalogPlayer.stop(shutdown)
        if(shutdown) workers.shutdownNow()
    }
    private class Session(host:ViewGroup,val loader:ClassLoader,val term:String,val model:SearchModel,val owner:WeakReference<Any>):
        ViewTreeObserver.OnGlobalLayoutListener,View.OnAttachStateChangeListener,ViewTreeObserver.OnScrollChangedListener {
        val list=WeakReference(host)
        var closed=false
            private set
        private var pending=false
        private var generation=0
        private val originals=sortedMapOf<Int,List<CatalogSong>>()
        private val cloud=sortedMapOf<Int,List<CatalogSong>>()
        private val requests=mutableMapOf<Int,Future<*>>()
        private var plan=emptyMap<String,SearchSlot>()
        private var reported=""
        private var lastRows=0
        private var fallback:SearchRows.Scrolling?=null
        private var inline=false
        private fun dropFallback() {
            val active=fallback ?: return
            fallback=null;runCatching { active.remove() }
        }
        private var variants=emptyList<CatalogSong>()
        private var changes=0
        private var firstChild:WeakReference<View>?=null
        private var tailChild:WeakReference<View>?=null
        private val select:(View,CatalogSong)->Unit={ row,song ->
            val rev=changes
            val act=runCatching { owner.get()?.let { it.javaClass.getMethod("getActivity").invoke(it) as? android.app.Activity } }.getOrNull()
            SearchRows.options(row,song,variants,act) { active() && rev==changes && row.isInside(list.get()) }
        }
        private val lane=SearchLane(model,select)
        private fun active()=!closed && enabled() && runCatching { query(loader)==term }.getOrDefault(false)
        private val later=Runnable { schedule() }
        fun rebound(row:LinearLayout) { lane.unbind(row) }


        private val visibleBounds=Rect()
        private val redraw=Runnable {
            pending=false
            safely {
                val host=list.get() ?: return@safely
                if(closed || !enabled()) return@safely
                if(query(loader)!=term) { close();return@safely }
                if(!host.isAttachedToWindow || !host.isShown || !host.getGlobalVisibleRect(visibleBounds)) return@safely
                for(index in originals.keys) if(index<10 && index !in requests && originals[index]?.isNotEmpty()==true) request(index)
                firstChild=WeakReference(host.getChildAt(0));tailChild=WeakReference(host.getChildAt(host.childCount-1))
                if(plan.isEmpty()) { lane.clear();return@safely }
                val state=lane.reconcile(host,plan,bindings) { bindings[it] }
                if(state.mounted>0) { inline=true;dropFallback() }
                else if(!inline && fallback==null && state.layout==0) {
                    fallback=SearchRows.fallback(host,plan.values.flatMap { it.following }+plan.values.mapNotNull { it.alternative },select)
                }
                val mode=when { state.mounted>0->"inline";fallback!=null->"scrolling";else->"waiting" }
                if (mode!=reported || state.rows!=lastRows) {
                    lastRows=state.rows
                    reported=mode
                    val first=(0 until minOf(host.childCount,5)).joinToString(",") { host.getChildAt(it).kind }
                    GlassLog.i("search render=$mode first=$first bound=${bindings.size} $state")
                }
            }
        }
        private fun request(page:Int) {
            val version=generation
            requests[page]=workers.submit {
                if(!enabled() || Thread.currentThread().isInterrupted) return@submit
                val result=runCatching { CatalogSearch.fetch(term,page) }
                ui.post { safely {
                    if(closed || generation!=version || !enabled() || query(loader)!=term) return@safely
                    val rows=result.getOrNull()
                    if(rows==null) { GlassLog.w("search unavailable page=$page ${result.exceptionOrNull()?.javaClass?.simpleName}");return@safely }
                    cloud[page]=rows
                    update()
                    GlassLog.i("search page=$page qq=${originals[page]?.size} netease=${rows.size} shared=${plan.values.count { it.alternative!=null }}")
                } }
            }
        }
        fun page(index:Int,rows:List<CatalogSong>) {
            if(closed) return
            originals[index]=rows
            update()
        }
        private fun update() {
            val rows=originals.values.flatten()
            lane.index(rows)
            variants=cloud.values.flatten().distinctBy { it.id }
            plan=CatalogSearch.plan(rows,variants)
            changes++;dropFallback();schedule()
            ui.removeCallbacks(later);ui.postDelayed(later,350L)
        }
        fun schedule() { if(!closed && !pending) pending=ui.post(redraw) }
        override fun onGlobalLayout()=schedule()
        override fun onScrollChanged() {
            // Recycler binding and layout events cover normal scrolling. A preloaded offscreen
            // tab may become visible before a new row is bound.
            val host=list.get() ?: return
            if(requests.isEmpty() || host.getChildAt(0)!==firstChild?.get() || host.getChildAt(host.childCount-1)!==tailChild?.get()) schedule()
        }
        override fun onViewAttachedToWindow(v:View) { watchTree(v);schedule() }
        override fun onViewDetachedFromWindow(v:View) {
            unwatch(v)
            // Avoid stale actions on a detached, cached tab. The session can be rebound on attach.
            firstChild=null;tailChild=null
            ui.post { if (!v.isAttachedToWindow) safely { lane.clear() } }
        }
        private fun unwatch(v:View) {
            val tree=v.viewTreeObserver
            if(tree.isAlive) { tree.removeOnGlobalLayoutListener(this);tree.removeOnScrollChangedListener(this) }
        }
        private fun watchTree(v:View) {
            v.viewTreeObserver.addOnGlobalLayoutListener(this);v.viewTreeObserver.addOnScrollChangedListener(this)
        }
        fun watch() {
            val host=list.get() ?: return
            host.addOnAttachStateChangeListener(this)
            if(host.isAttachedToWindow) watchTree(host)
        }
        fun close() {
            if(closed) return
            closed=true;generation++;ui.removeCallbacks(redraw);ui.removeCallbacks(later)
            requests.values.forEach { it.cancel(true) };requests.clear()
            firstChild=null;tailChild=null
            val host=list.get() ?: return
            unwatch(host);host.removeOnAttachStateChangeListener(this);dropFallback()
            lane.clear()
        }
    }
}
