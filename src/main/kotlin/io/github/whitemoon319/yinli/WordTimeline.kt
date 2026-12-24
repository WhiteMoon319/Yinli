package io.github.whitemoon319.yinli

import com.hchen.superlyricapi.model.Line
import kotlin.math.PI
import kotlin.math.sin

/** Converts the time of a sung word to the measured text distance, independent of wrapping. */
internal class WordTimeline(line:Line,private val edges:FloatArray) {
    private val words=line.words.orEmpty()
    private val times=LongArray(words.size)
    private val ends=LongArray(words.size)
    private val relative = words.isNotEmpty() && line.start>0L && words[0].start<line.start &&
        words.last().end<=line.end-line.start+100 && words[0].start<250
    init {
        val base=if(relative) line.start else 0L
        for (i in words.indices) times[i]=(words[i].start+base).coerceAtLeast(if(i>0) times[i-1] else line.start)
        for (i in words.indices) {
            val limit=if(i<words.lastIndex) times[i+1] else line.end
            val recorded=words[i].end+base
            val stop=if (recorded<=times[i] || limit-recorded in 0L..50L) limit else minOf(recorded,limit)
            ends[i]=maxOf(times[i]+1,stop)
        }
    }
    private fun index(t:Long):Int {
        var lo=0;var hi=times.size
        while(lo<hi) { val m=(lo+hi) ushr 1; if(times[m]<=t) lo=m+1 else hi=m }
        return lo-1
    }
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
