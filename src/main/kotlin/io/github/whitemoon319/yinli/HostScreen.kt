package io.github.whitemoon319.yinli

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.*
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.*
import org.json.JSONObject
import kotlin.math.roundToInt

/** Resource-free host page. No Activity, dialog window, WebView or Compose runtime required. */
internal class HostScreen(ctx:Context):FrameLayout(ctx) {
    val night=dark()
    val ink=YinliUi.text(night)
    val muted=YinliUi.detail(night)
    val accent=YinliUi.accent(night)
    private val surface=YinliUi.surface(night)
    private val edge=if(night) 0x18ffffff else 0x100b2732
    private val bar=LinearLayout(ctx)
    val scroll=ScrollView(ctx)
    val body=LinearLayout(ctx)
    private val column=LinearLayout(ctx)
    private var card:LinearLayout?=null
    var goBack:()->Unit={}
    var leave:()->Unit={}
    var dispose:()->Unit={}
    @Volatile var epoch=0L
        private set
    var busy=false
    private fun lp(w:Int=-1,h:Int=-2,weight:Float=0f)=LinearLayout.LayoutParams(w,h,weight)
    fun label(s:String,size:Int,color:Int=ink,weight:Int=450)=TextView(context).apply {
        text=s;textSize=size.toFloat();setTextColor(color);gravity=Gravity.CENTER_VERTICAL
        typeface=Typeface.create(Typeface.DEFAULT,weight,false);includeFontPadding=false
        setLineSpacing(dp(2).toFloat(),1f);setTextIsSelectable(false)
        if(resources.configuration.fontScale>1.2f) breakStrategy=android.graphics.text.LineBreaker.BREAK_STRATEGY_BALANCED
    }
    private fun fill(color:Int,r:Int)=GradientDrawable().apply { setColor(color);cornerRadius=dp(r).toFloat() }
    private fun touch(v:View,action:()->Unit) {
        v.foreground=RippleDrawable(ColorStateList.valueOf(alpha(accent,35)),null,fill(Color.WHITE,16))
        v.isFocusable=true
        v.setOnClickListener {
            if(!busy) runCatching(action).onFailure {
                GlassLog.w("settings action ${it.javaClass.simpleName}")
                Toast.makeText(context,"暂时无法打开此项",Toast.LENGTH_SHORT).show()
            }
        }
    }
    init {
        isClickable=true;isFocusableInTouchMode=true
        setBackgroundColor(YinliUi.page(night))
        column.orientation=LinearLayout.VERTICAL
        bar.gravity=Gravity.CENTER_VERTICAL;bar.minimumHeight=dp(58);bar.setPadding(dp(4),dp(4),dp(12),dp(4))
        column.addView(bar,-1,-2)
        body.orientation=LinearLayout.VERTICAL;body.setPadding(dp(18),dp(6),dp(18),dp(32))
        scroll.isVerticalScrollBarEnabled=false;scroll.overScrollMode=OVER_SCROLL_IF_CONTENT_SCROLLS
        scroll.addView(body,-1,-2);column.addView(scroll,lp(-1,0,1f))
        addView(column,LayoutParams(-1,-1,Gravity.CENTER_HORIZONTAL))
        setOnApplyWindowInsetsListener { _,insets ->
            val p=insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            setPadding(p.left,p.top,p.right,p.bottom);insets
        }
    }
    override fun onMeasure(w:Int,h:Int) {
        val limit=dp(660)
        column.layoutParams.width=if(MeasureSpec.getSize(w)-paddingLeft-paddingRight>limit) limit else -1
        super.onMeasure(w,h)
    }
    override fun dispatchKeyEvent(event:KeyEvent):Boolean {
        if(event.keyCode!=KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(event)
        if(event.action==KeyEvent.ACTION_UP && !event.isCanceled) goBack()
        return true
    }
    fun release() {
        epoch++;val old=leave;leave={};old()
    }
    override fun onDetachedFromWindow() { release();dispose();super.onDetachedFromWindow() }
    fun begin(title:String,back:()->Unit,action:String="",save:()->Unit={}) {
        release();goBack=back;bar.removeAllViews();body.removeAllViews();card=null
        accessibilityPaneTitle=title
        val nav=Symbol(context,"back",ink).apply { contentDescription="返回" }
        touch(nav,back);bar.addView(nav,dp(48),dp(48))
        bar.addView(label(title,20,ink,700).apply { isAccessibilityHeading=true },lp(0,-2,1f))
        if(action.isNotEmpty()) {
            val btn=label(action,15,accent,650).apply { gravity=Gravity.CENTER;setPadding(dp(12),0,dp(12),0);minHeight=dp(48) }
            touch(btn,save);bar.addView(btn,-2,-2)
        } else if(title=="音璃设置") {
            bar.addView(label(BuildConfig.VERSION_NAME,12,accent,650).apply {
                setPadding(dp(10),dp(4),dp(10),dp(4));background=fill(alpha(accent,24),16)
            },lp(-2,-2).apply { rightMargin=dp(8) })
        }
        if(isAttachedToWindow) requestFocus()
        scroll.scrollTo(0,0)
    }
    fun heading(s:String) {
        (bar.getChildAt(1) as? TextView)?.text=s
        accessibilityPaneTitle=s
    }
    fun qrArea():Pair<ImageView,TextView> {
        val image=ImageView(context).apply {
            adjustViewBounds=true;maxHeight=dp(264);maxWidth=dp(264);contentDescription="网易云音乐登录二维码"
            background=fill(Color.WHITE,20);setPadding(dp(9),dp(9),dp(9),dp(9));visibility=GONE
        }
        body.addView(image,lp(-2,-2).apply { gravity=Gravity.CENTER_HORIZONTAL;topMargin=dp(24) })
        val status=note("正在申请二维码…").apply { gravity=Gravity.CENTER;accessibilityLiveRegion=ACCESSIBILITY_LIVE_REGION_POLITE }
        return image to status
    }
    fun restore(y:Int) {
        val id=epoch
        scroll.post { if(epoch==id) scroll.scrollTo(0,y) }
    }
    fun section(title:String) {
        card=null
        body.addView(label(title,13,muted,600).apply {
            isAccessibilityHeading=true;setPadding(dp(8),dp(20),dp(6),dp(8))
        },-1,-2)
    }
    fun note(text:String):TextView=label(text,14,muted).also {
        it.setLineSpacing(dp(4).toFloat(),1f);it.setPadding(dp(9),dp(13),dp(9),dp(6));body.addView(it,-1,-2);card=null
    }
    private fun addLine(v:View,indent:Int=16) {
        val group=card ?: LinearLayout(context).apply {
            orientation=LinearLayout.VERTICAL;background=fill(surface,21);clipToOutline=true
            body.addView(this,-1,-2);card=this
        }
        if(group.childCount>0) group.addView(View(context).apply { setBackgroundColor(edge) },lp(-1,1).apply { leftMargin=dp(indent);rightMargin=dp(16) })
        group.addView(v,-1,-2)
    }
    private fun line()=LinearLayout(context).apply {
        gravity=Gravity.CENTER_VERTICAL;minimumHeight=dp(58);setPadding(dp(16),dp(12),dp(12),dp(12))
    }
    private fun LinearLayout.stack(title:String,sub:String,hero:Boolean=false):TextView {
        val box=LinearLayout(context).apply { orientation=LinearLayout.VERTICAL;setPadding(0,0,dp(8),0) }
        box.addView(label(title,if(hero) 20 else 16,if(hero) YinliUi.bannerTitle(night) else ink,if(hero) 700 else 550),-1,-2)
        val hint=label(sub,13,if(hero) YinliUi.bannerDetail(night) else muted).apply {
            setPadding(0,dp(if(hero) 7 else 4),0,0);if(sub.isEmpty()) visibility=GONE
        }
        box.addView(hint,-1,-2);addView(box,lp(0,-2,1f));return hint
    }
    fun banner(title:String,sub:String,action:()->Unit):TextView {
        val frame=FrameLayout(context).apply { background=fill(if(night) 0xff153535.toInt() else 0xffd6f4ee.toInt(),24);clipToOutline=true }
        frame.addView(Landscape(context,night),-1,-1)
        val content=line().apply { minimumHeight=dp(110);setPadding(dp(20),dp(20),dp(12),dp(22)) }
        val hint=content.stack(title,sub,true)
        content.addView(Symbol(context,"next",YinliUi.bannerTitle(night)),dp(28),dp(28))
        frame.addView(content,-1,-2);touch(frame,action);body.addView(frame,-1,-2);card=null
        return hint
    }
    fun row(title:String,sub:String="",icon:String="",chosen:Boolean?=null,action:()->Unit):TextView {
        val v=line()
        if(icon.isNotEmpty()) {
            val tone=when(icon) {
                "lyric","glass" -> if(night) 0xffa5c5ff.toInt() else 0xff376bc3.toInt()
                "gesture","home" -> if(night) 0xffffcd8c.toInt() else 0xffaf6015.toInt()
                "backup","nav" -> if(night) 0xffc5b5ff.toInt() else 0xff7554ba.toInt()
                else -> accent
            }
            v.addView(Symbol(context,icon,tone).apply { background=fill(alpha(tone,27),12) },lp(dp(38),dp(38)).apply { rightMargin=dp(13) })
        }
        val hint=v.stack(title,sub)
        if(chosen!=null) {
            v.isSelected=chosen
            if(chosen) v.setBackgroundColor(alpha(accent,18))
        }
        v.addView(Symbol(context,when(chosen){true->"check";false->"ring";else->"next"},if(chosen==true) accent else muted),dp(27),dp(27))
        touch(v,action);addLine(v,if(icon.isEmpty()) 16 else 67);return hint
    }
    fun toggle(title:String,sub:String,on:Boolean,action:(Boolean,(Boolean)->Unit)->Unit) {
        val v=line();v.stack(title,sub)
        val button=object:View(context) {
            val pen=Paint(Paint.ANTI_ALIAS_FLAG)
            override fun onDraw(c:Canvas) {
                val r=height*.5f;val gap=dp(3).toFloat()
                pen.color=if(isSelected) accent else if(night) 0xff495560.toInt() else 0xffc4cdd3.toInt()
                c.drawRoundRect(0f,0f,width.toFloat(),height.toFloat(),r,r,pen)
                pen.color=if(isSelected && night) 0xff103c32.toInt() else Color.WHITE
                c.drawCircle(if(isSelected) width-r else r,r,r-gap,pen)
            }
        }
        button.importantForAccessibility=IMPORTANT_FOR_ACCESSIBILITY_NO
        v.addView(button,lp(dp(44),dp(26)).apply { rightMargin=dp(4) })
        v.accessibilityDelegate=object:View.AccessibilityDelegate(){
            @Suppress("DEPRECATION")
            override fun onInitializeAccessibilityNodeInfo(host:View,info:AccessibilityNodeInfo) {
                super.onInitializeAccessibilityNodeInfo(host,info);info.className="android.widget.Switch";info.isCheckable=true;info.isChecked=button.isSelected
            }
        }
        fun update(value:Boolean) { button.isSelected=value;button.invalidate();v.stateDescription=if(value) "已开启" else "已关闭" }
        update(on);touch(v) { action(!button.isSelected,::update) };addLine(v)
    }
    fun button(name:String,primary:Boolean=true,danger:Boolean=false,action:()->Unit):TextView {
        card=null
        val color=if(danger) (if(night) 0xffffa8a8.toInt() else 0xffb52e38.toInt()) else accent
        val b=label(name,16,if(!primary) color else if(night) 0xff10251e.toInt() else Color.WHITE,650)
        b.gravity=Gravity.CENTER;b.setPadding(dp(14),dp(12),dp(14),dp(12));b.minHeight=dp(52)
        b.background=fill(if(primary) color else surface,17);touch(b,action)
        body.addView(b,lp().apply { topMargin=dp(if(primary) 20 else 10) });return b
    }
    fun arrange(chosen:MutableList<String>,all:List<String>,required:String?) {
        val y=scroll.scrollY;body.removeAllViews();card=null
        section("已显示 · ${chosen.size} 项")
        for((i,name) in chosen.withIndex()) {
            val v=line().apply { setPadding(dp(15),dp(5),dp(4),dp(5)) }
            v.addView(label(name,16),lp(0,-2,1f))
            fun command(glyph:String,hint:String,enabled:Boolean,run:()->Unit) {
                val btn=Symbol(context,glyph,if(enabled) accent else alpha(muted,65)).apply { contentDescription="$hint$name" }
                if(enabled) touch(btn) { run();arrange(chosen,all,required) }
                btn.isEnabled=enabled;v.addView(btn,dp(48),dp(48))
            }
            command("up","上移",i>0) { java.util.Collections.swap(chosen,i,i-1) }
            command("down","下移",i<chosen.lastIndex) { java.util.Collections.swap(chosen,i,i+1) }
            command("minus","隐藏",name!=required && chosen.size>1) { chosen.removeAt(i) }
            addLine(v)
        }
        val hidden=all.filterNot { it in chosen }
        if(hidden.isNotEmpty()) section("已隐藏 · 点按添加")
        for(name in hidden) row(name,icon="plus") { chosen.add(name);arrange(chosen,all,required) }
        note(if(required==null) "用箭头调整顺序，至少保留一项。" else "用箭头调整顺序，播放按钮始终保留。")
        button("恢复默认顺序",false) { chosen.clear();chosen.addAll(all);arrange(chosen,all,required) }
        restore(y)
    }
    fun home(data:JSONObject,back:()->Unit,route:(SettingsPage)->Unit,launch:(SettingsPage)->Unit):TextView {
        begin("音璃设置",back)
        val status=banner("音源与缓存","正在读取网易云登录状态…") { route(SettingsPage.SOURCE) }
        section("听歌体验")
        row("播放页","方向、封面与按钮","play") { route(SettingsPage.PLAYER) }
        row("歌词与舞台","${LyricStyle.from(data.txt("lyricStyle")).title} · 背景与配色","lyric") { route(SettingsPage.LYRICS) }
        row("手势","上滑、双击与长按","gesture") { route(SettingsPage.GESTURES) }
        section("界面")
        row("音璃首页","分区与快捷入口","home") { route(SettingsPage.HOME) }
        row("液态玻璃","底栏与动态取色","glass") { route(SettingsPage.GLASS) }
        row("导航与精简","导航栏与隐藏项","nav") { route(SettingsPage.NAV) }
        section("维护")
        row("性能与诊断",icon="pulse") { route(SettingsPage.DIAGNOSTICS) }
        row("备份与恢复",icon="backup") { launch(SettingsPage.BACKUP) }
        row("全部设置","打开音璃应用", "out") { launch(SettingsPage.ROOT) }
        return status
    }
    private class Symbol(ctx:Context,id:String,color:Int):View(ctx) {
        private val pen=Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color=color;strokeWidth=1.85f;strokeCap=Paint.Cap.ROUND;strokeJoin=Paint.Join.ROUND;style=Paint.Style.STROKE
        }
        private val path=Path().apply {
            fun line(vararg pts:Int) { moveTo(pts[0].toFloat(),pts[1].toFloat());for(i in 2 until pts.size step 2) lineTo(pts[i].toFloat(),pts[i+1].toFloat()) }
            fun circle(x:Int,y:Int,r:Int)=addCircle(x.toFloat(),y.toFloat(),r.toFloat(),Path.Direction.CW)
            when(id) {
                "back" -> { line(11,4,3,12,11,20);line(4,12,21,12) }
                "next" -> line(9,5,16,12,9,19)
                "check" -> { circle(12,12,9);line(8,12,11,15,16,9) }
                "ring" -> circle(12,12,8)
                "up" -> line(6,15,12,9,18,15)
                "down" -> line(6,9,12,15,18,9)
                "minus" -> { circle(12,12,8);line(9,12,15,12) }
                "plus" -> { line(5,12,19,12);line(12,5,12,19) }
                "home" -> line(3,10,12,3,21,10,21,20,15,20,15,14,9,14,9,20,3,20,3,10)
                "play" -> { circle(12,12,9);line(10,8,16,12,10,16,10,8) }
                "lyric" -> { line(3,6,21,6);line(3,12,11,12);line(3,18,7,18);circle(15,18,3);line(18,18,18,10,21,11) }
                "nav" -> { line(4,6,10,6);circle(14,6,2);line(17,6,20,6);line(4,12,6,12);circle(9,12,2);line(12,12,20,12);line(4,18,12,18);circle(15,18,2);line(18,18,20,18) }
                "gesture" -> { moveTo(6f,11f);cubicTo(1f,1f,17f,-1f,16f,8f);line(6,15,10,20,17,20,20,14,19,12,13,10,13,7);moveTo(13f,7f);cubicTo(13f,4f,10f,4f,10f,7f);lineTo(10f,15f);lineTo(8f,13f);quadTo(5f,12f,6f,15f) }
                "glass" -> { line(2,9,12,3,22,9,12,15,2,9);line(3,15,12,21,21,15) }
                "pulse" -> line(2,12,6,12,10,4,14,20,18,12,22,12)
                "backup" -> { line(4,9,4,20,20,20,20,9);line(3,4,21,4,21,9,3,9,3,4);line(10,13,14,13) }
                "out" -> { line(10,5,4,5,4,20,19,20,19,14);line(11,13,20,4);line(13,4,20,4,20,11) }
            }
        }
        private val small=id=="next"
        override fun onDraw(c:Canvas) {
            val s=minOf(width,height,dp(if(small) 18 else 23))/24f
            c.save();c.translate(width/2f-12*s,height/2f-12*s);c.scale(s,s);c.drawPath(path,pen);c.restore()
        }
    }
    /** Draw the banner at its actual size, allocating the artwork only when resized. */
    private class Landscape(ctx:Context,val night:Boolean):View(ctx) {
        private val brush=Paint(Paint.ANTI_ALIAS_FLAG)
        private val clip=Path()
        private val near=Path();private val far=Path();private val middle=Path()
        private var sky:Shader?=null
        override fun onSizeChanged(w:Int,h:Int,oldw:Int,oldh:Int) {
            val x=w.toFloat();val y=h.toFloat()
            clip.rewind();clip.addRoundRect(0f,0f,x,y,dp(24).toFloat(),dp(24).toFloat(),Path.Direction.CW)
            sky=LinearGradient(0f,0f,x,y,if(night) 0xff16332f.toInt() else 0xffdcf6ee.toInt(),if(night) 0xff254559.toInt() else 0xffb8dfef.toInt(),Shader.TileMode.CLAMP)
            fun ridge(p:Path,base:Float,tip:Float,end:Float) {
                p.rewind();p.moveTo(0f,y);p.lineTo(0f,base*y)
                p.cubicTo(.28f*x,1.03f*y,.44f*x,base*y,.63f*x,.79f*y)
                p.cubicTo(.78f*x,.66f*y,.82f*x,tip*y,x,end*y);p.lineTo(x,y);p.close()
            }
            ridge(far,.82f,.26f,.31f);ridge(middle,.96f,.52f,.64f)
            near.apply { rewind();moveTo(x,y*.53f);cubicTo(.9f*x,.55f*y,.85f*x,.95f*y,.63f*x,.87f*y);quadTo(.49f*x,.82f*y,.28f*x,y);lineTo(x,y);close() }
        }
        override fun onDraw(c:Canvas) {
            c.save();c.clipPath(clip)
            brush.shader=sky;c.drawRect(0f,0f,width.toFloat(),height.toFloat(),brush);brush.shader=null
            val x=.80f*width;val y=if(resources.configuration.fontScale>1.2f) .18f*height else .34f*height
            brush.color=0x30fffbe4;c.drawCircle(x,y,dp(25).toFloat(),brush)
            brush.color=0xfffff3ce.toInt();c.drawCircle(x,y,dp(14).toFloat(),brush)
            brush.color=if(night) 0x6334767a else 0x4756aaa9;c.drawPath(far,brush)
            brush.color=if(night) 0x7d15515a else 0x58439794;c.drawPath(middle,brush)
            brush.color=if(night) 0xff10383f.toInt() else 0x8a25867c.toInt();c.drawPath(near,brush);c.restore()
        }
    }
}
