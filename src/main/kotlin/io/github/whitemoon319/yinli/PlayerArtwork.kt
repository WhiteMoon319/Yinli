package io.github.whitemoon319.yinli

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.media.MediaMetadata
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.ImageView

/** A view may still contain a temporary drawable when the player opens. */
internal enum class ArtworkSource { VIEW, SESSION, SONG }
internal fun Track.acceptsArtwork(source:ArtworkSource) = !hasArtwork || source>artSource

/** The same song can be reported again while QQ is still decoding its image. */
internal val Track.hasArtwork get() = cover != null && !cover.isRecycled

internal fun Track.keepArtwork(previous:Track, invalidate:Boolean):Track {
    if (hasArtwork || invalidate || key.isEmpty() || key!=previous.key || !previous.hasArtwork) return this
    return copy(cover=previous.cover, accent=previous.accent, artSource=previous.artSource)
}

/** Only inspect software bitmaps on a worker thread. Transparent vinyl corners alone are valid. */
internal fun Bitmap.hasArtPixels():Boolean {
    if (isRecycled || width<2 || height<2) return false
    if (!hasAlpha()) return true
    for (y in 1..5) for (x in 1..5) {
        if (Color.alpha(getPixel(width*x/6,height*y/6))>=64) return true
    }
    return false
}

// QQ's normal and expanded MiniBar share a transparent record with a black hub and
// two opposite gray highlights. Check the pattern, never just size, darkness or round corners.
private fun Bitmap.isMinibarRecord():Boolean {
    if (width!=height || width<40) return false
    fun sample(x:Int,y:Int)=getPixel(width*x/100,height*y/100)
    fun gray(x:Int,y:Int,low:Int,high:Int):Boolean {
        val p=sample(x,y)
        val r=Color.red(p);val g=Color.green(p);val b=Color.blue(p)
        return Color.alpha(p)>=235 && r in low..high && maxOf(r,g,b)-minOf(r,g,b)<=7
    }
    if (!gray(50,50,0,6) || !gray(50,38,0,7) || !gray(60,50,0,7)) return false
    if (!gray(20,20,1,26) || !gray(80,80,1,26) || !gray(50,30,1,30)) return false
    if (!gray(20,80,57,118) || !gray(80,20,57,118) || !gray(25,75,60,122) || !gray(75,25,60,122)) return false
    // A flattened copy can have opaque black corners. Keep ordinary grayscale covers.
    fun outside(x:Int,y:Int)=Color.alpha(sample(x,y))<24 || gray(x,y,0,5)
    return outside(6,6) && outside(94,6) && outside(6,94) && outside(94,94)
}

/** Only use for QQ-owned candidates. Do not second-guess a user's chosen artwork. */
internal fun Bitmap.isHostArtwork()=hasArtPixels() && !isMinibarRecord()

/** An empty album bitmap can arrive alongside a valid track or display bitmap. */
internal fun MediaMetadata.artworkCandidate():Bitmap? {
    fun usable(image:Bitmap?):Bitmap? {
        if (image==null || image.isRecycled) return null
        return runCatching {
            val readable=if (image.config==Bitmap.Config.HARDWARE) image.copy(Bitmap.Config.ARGB_8888,false) else image
            readable?.takeIf { it.isHostArtwork() }
        }.getOrNull()
    }
    return usable(getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART))
        ?: usable(getBitmap(MediaMetadata.METADATA_KEY_ART))
        ?: usable(getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON))
        ?: usable(description.iconBitmap)
}

/** Bound misses per opening and song. Piggyback on playback reads, never on the drawing loop. */
internal class ArtworkRetry {
    private var key=""
    private var start=0L
    private var attempt=0
    fun reset() { key="";attempt=0 }
    fun due(song:Track, now:Long):Boolean {
        if (song.key.isEmpty() || !song.acceptsArtwork(ArtworkSource.SONG)) { reset();return false }
        if (song.key!=key) { key=song.key;start=now;attempt=0 }
        val delay=when(attempt) { 0->0L;1->400L;2->1200L;3->2800L;4->6000L;else->return false }
        if (now-start<delay) return false
        attempt++
        return true
    }
}

/** Measure in the current traversal, including the first frame after the lyric panel was GONE. */
internal class PlayerCoverFrame(context:Context, val art:ImageView):FrameLayout(context) {
    var landscape=false
        set(value) { if (field!=value) { field=value;requestLayout() } }
    init {
        clipChildren=false;clipToPadding=false
        addView(art,LayoutParams(0,0,Gravity.CENTER))
    }
    override fun onMeasure(widthMeasureSpec:Int,heightMeasureSpec:Int) {
        super.onMeasure(widthMeasureSpec,heightMeasureSpec)
        val side=minOf(measuredWidth-dp(26),measuredHeight-dp(if(landscape) 8 else 34)).coerceAtLeast(0)
        val spec=MeasureSpec.makeMeasureSpec(side,MeasureSpec.EXACTLY)
        art.measure(spec,spec)
    }
}
