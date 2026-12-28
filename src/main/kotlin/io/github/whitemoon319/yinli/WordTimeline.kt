package io.github.whitemoon319.yinli

import com.hchen.superlyricapi.model.Line
import kotlin.math.PI
import kotlin.math.sin

/** Shared ordered projection for the list, Still, and the WebView timeline. */
internal object LyricProjection {
    fun rows(source:List<Line>)=source.filterNot { it.text.isNullOrBlank() }.sortedBy { it.start }
    fun subtitles(line:Line,trans:Boolean,roma:Boolean): Pair<String,String> {
        val main=line.text.orEmpty().trim()
        val first=if(trans) line.translation.orEmpty().trim().takeUnless { it==main }.orEmpty() else ""
        val second=if(roma) line.phonetic.orEmpty().trim().takeUnless { it==main || it==first }.orEmpty() else ""
        return first to second
    }
    fun secondary(line:Line,trans:Boolean,roma:Boolean):String {
        val (translation,phonetic)=subtitles(line,trans,roma)
        return listOf(phonetic,translation).filter { it.isNotEmpty() }.joinToString("\n")
    }
    inline fun index(count:Int,time:Long,start:(Int)->Long):Int {
        var lo=0;var hi=count
        while (lo<hi) { val mid=(lo+hi) ushr 1;if (start(mid)<=time) lo=mid+1 else hi=mid }
        return lo-1
    }
    // UTF-16 offsets used by StaticLayout. Keep combining marks and joined emoji together.
    fun clusters(text:String):IntArray {
        val breaker=android.icu.text.BreakIterator.getCharacterInstance(java.util.Locale.ROOT)
        breaker.setText(text)
        val out=IntArray(text.length+1)
        var n=0;var offset=breaker.first()
        while (offset!=android.icu.text.BreakIterator.DONE) {
            out[n++]=offset;offset=breaker.next()
        }
        return out.copyOf(n)
    }
    fun sweep(edges:FloatArray,start:Int,end:Int,fraction:Float):Float {
        val x=start+(end-start)*fraction.coerceIn(0f,1f)
        val i=x.toInt().coerceIn(start,end)
        return if (i>=end) edges[end] else edges[i]+(edges[i+1]-edges[i])*(x-i)
    }
    fun base(line:Line):Long {
        val words=line.words.orEmpty()
        return if(words.isNotEmpty() && line.start>0L && words[0].start<line.start &&
            words.last().end<=line.end-line.start+100 && words[0].start<250) line.start else 0L
    }
}

/** Converts the time of a sung word to the measured text distance, independent of wrapping. */
internal class WordTimeline(line:Line,private val edges:FloatArray) {
    private val words=line.words.orEmpty()
    private val times=LongArray(words.size)
    private val ends=LongArray(words.size)
    init {
        val base=LyricProjection.base(line)
        for (i in words.indices) times[i]=(words[i].start+base).coerceAtLeast(if(i>0) times[i-1] else line.start)
        for (i in words.indices) {
            val limit=if(i<words.lastIndex) times[i+1] else line.end
            val recorded=words[i].end+base
            val stop=if (recorded<=times[i] || limit-recorded in 0L..50L) limit else minOf(recorded,limit)
            ends[i]=maxOf(times[i]+1,stop)
        }
    }
    private fun index(t:Long)=LyricProjection.index(times.size,t) { times[it] }
    fun start(i:Int)=times[i]
    fun end(i:Int)=ends[i]
    fun distance(t:Long):Float? {
        if (times.isEmpty() || edges.size!=times.size+1) return null
        val i=index(t)
        if(i<0) return -10000f
        if(i==times.lastIndex && t>=ends[i]) return edges.last()+10000f
        val part=((t-times[i]).toFloat()/(ends[i]-times[i])).coerceIn(0f,1f)
        return edges[i]+(edges[i+1]-edges[i])*part
    }
    fun sounding(t:Long): Int {
        val i=index(t)
        return if (i>=0 && t<ends[i]) i else -1
    }
    fun pulse(t:Long, i:Int): Float {
        if (i !in times.indices || t<times[i] || t>=ends[i]) return 0f
        val length=ends[i]-times[i]
        return sin(PI*(t-times[i])/length).toFloat()*(length/220f).coerceAtMost(1f)
    }
    fun sustain(t:Long):Float {
        val i=index(t)
        if(i<0 || t>=ends[i]) return 0f
        val length=ends[i]-times[i]
        if (length<=490) return 0f
        return sin(PI*(t-times[i])/length).toFloat()*((length-490)/850f).coerceIn(0f,1f)
    }
}
