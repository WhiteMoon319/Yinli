package io.github.whitemoon319.yinli

import android.app.Activity
import android.graphics.*
import android.os.Bundle
import android.os.SystemClock
import android.view.Gravity
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import com.hchen.superlyricapi.model.Line
import com.hchen.superlyricapi.model.Word

/** Silent preview using the same WebView, separate private cache and scrolling lyrics as PlayerPanel. */
class FoliaPreview:Activity() {
    private fun artwork(colors:IntArray)=Bitmap.createBitmap(320,320,Bitmap.Config.ARGB_8888).apply {
        val canvas=Canvas(this);val brush=Paint(Paint.ANTI_ALIAS_FLAG)
        brush.shader=LinearGradient(0f,0f,155f,320f,colors,floatArrayOf(0f,.6f,1f),Shader.TileMode.CLAMP)
        canvas.drawPaint(brush);brush.shader=null;brush.color=0xffffe7b2.toInt();canvas.drawCircle(220f,130f,46f,brush)
    }
    private val warm=artwork(intArrayOf(0xff812b4a.toInt(),0xffed884a.toInt(),0xff7a3442.toInt()))
    private val cool=artwork(intArrayOf(0xff203071.toInt(),0xff2685bf.toInt(),0xff103551.toInt()))
    private val translations=listOf("Dusk","The distant coast","Lights in the city","An empty platform","The next page","See you tomorrow","Another journey","Between the hills","At twilight")
    private val sounds=listOf("bó mù","yuǎn chù de hǎi àn","chéng shì de chuāng liàng le","fēng chuī guò kōng kuàng de zhàn tái","lǚ tú de xià yí yè","wǎn ān míng tiān jiàn","xià yí duàn lǚ chéng","shān gǔ zhī jiān","mù sè lǐ")
    private var example=Track(key="study",title="暮色",artist="音璃 · 静默预览",duration=23400L,cover=warm,accent=0xffed884a.toInt(),
        lines=listOf("薄暮","远处的海岸","城市的窗亮了","风吹过空旷的站台","旅途的下一页","晚安，明天见","下一段旅程","山谷之间","暮色里").mapIndexed { i,text ->
            val t=i*2600L
            Line(text,t,t+2500,text.mapIndexed { j,ch -> Word(ch.toString(),t+2400*j/text.length,t+2400*(j+1)/text.length) },translations[i],sounds[i])
        })
    private lateinit var pane:FoliaPane
    private lateinit var readingButton:TextView
    private var start=0L
    private var elapsed=5200L
    private var running=true
    private val tick=object:Runnable {
        override fun run() {
            val time=SystemClock.uptimeMillis()
            if (running) elapsed=(elapsed+time-start)%example.duration
            start=time
            pane.words.update(example.lines,elapsed,running)
            val label=if(pane.words.reading) "回到舞台" else "全部歌词"
            if (readingButton.text!=label) readingButton.text=label
            pane.sync(example,elapsed,if (running) 1f else 0f)
            pane.postDelayed(this,if (!running || pane.words.reading) 120 else 33)
        }
    }
    override fun onCreate(state:Bundle?) {
        super.onCreate(state)
        val root=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL;setBackgroundColor(0xff101523.toInt()) }
        root.setOnApplyWindowInsetsListener { v,insets ->
            val i=insets.getInsets(android.view.WindowInsets.Type.systemBars() or android.view.WindowInsets.Type.displayCutout())
            v.setPadding(i.left,i.top,i.right,i.bottom);insets
        }
        val config=options()
        val words=LyricsCanvas(this,{ elapsed=it;start=SystemClock.uptimeMillis() },{},config)
        if (config.enabled("dynamic")) words.setAccent(example.accent)
        pane=FoliaPane(this,words,config,webStill=intent.getBooleanExtra("webStill",false))
        val tabs=LinearLayout(this)
        val strip=HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled=false;addView(tabs) }
        val controls=LinearLayout(this)
        fun button(bar:LinearLayout,title:String, click:(TextView)->Unit):TextView {
            val label=TextView(this).apply {
                text=title;textSize=16f;setTextColor(Color.WHITE);gravity=Gravity.CENTER
                setOnClickListener { click(this) }
            }
            if (bar===tabs) bar.addView(label,root.dp(72),-1) else bar.addView(label,LinearLayout.LayoutParams(0,-1,1f))
            return label
        }
        val modes=LyricStyle.entries.filter { it.renderer!=null }
        fun select(mode:LyricStyle) {
            words.switchStyle(mode)
            val tab=tabs.getChildAt(modes.indexOf(mode))
            strip.post { strip.smoothScrollTo(tab.left-(strip.width-tab.width)/2,0) }
            modes.forEachIndexed { i,item -> (tabs.getChildAt(i) as TextView).setTextColor(if (item==mode) 0xffffcc79.toInt() else 0xffb1b9c8.toInt()) }
        }
        modes.forEach { style -> button(tabs,style.title.substringAfter("· ")) { select(style) } }
        val requested=LyricStyle.from(intent.getStringExtra("mode").orEmpty())
        select(requested.takeIf { it.renderer!=null } ?: modes.first())
        root.addView(strip,-1,root.dp(52));root.addView(pane,LinearLayout.LayoutParams(-1,0,1f))
        button(controls,"资源包") { pane.managePack() }
        button(controls,"换封面") {
            val next=when(example.cover){warm->cool;cool->null;else->warm}
            example=example.copy(cover=next,accent=when(next){cool->0xff2685bf.toInt();warm->0xffed884a.toInt();else->0xffffc768.toInt()})
            if(config.enabled("dynamic")) words.setAccent(example.accent)
        }
        button(controls,"返回") { finish() }
        button(controls,"暂停") { running=!running;it.text=if (running) "暂停" else "继续";start=SystemClock.uptimeMillis() }
        readingButton=button(controls,"全部歌词") { words.toggleReading() }
        root.addView(controls,-1,root.dp(54));setContentView(root)
    }
    override fun onResume() {super.onResume();start=SystemClock.uptimeMillis();pane.post(tick)}
    override fun onPause() {pane.removeCallbacks(tick);pane.reset();super.onPause()}
    override fun onDestroy() {pane.dispose();super.onDestroy()}
}
