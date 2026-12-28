package io.github.whitemoon319.yinli

/** The player interactor reads QQ's song collection. MediaSession labels can be older
 * than that result, especially after restarting the app with playback paused. UI thread only. */
internal class FavoriteState {
    private var key=""
    private var confirmed:Boolean?=null
    private var displayed:Boolean?=null

    fun reset() { key="";confirmed=null;displayed=null }
    fun resolve(song:String, direct:Boolean?, session:Boolean?):Boolean? {
        if (song!=key) { reset();key=song }
        if (song.isEmpty()) return null
        if (direct!=null) confirmed=direct
        displayed=confirmed ?: session ?: displayed
        return displayed
    }

    companion object {
        fun canToggle(shown:Boolean?, fresh:Boolean?)=shown==null || fresh==null || fresh==shown
    }
}
