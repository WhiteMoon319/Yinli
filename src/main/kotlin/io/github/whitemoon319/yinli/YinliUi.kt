package io.github.whitemoon319.yinli

/** Shared dp values and opaque ARGB colors for host Views and module Compose screens. */
internal object YinliUi {
    const val margin=18
    const val cardRadius=21
    const val tileRadius=14
    const val playerRadius=28
    /** Dim shared by Yinli-owned host sheets (source picker and player menus). */
    const val dialogDim=0.32f
    fun page(dark:Boolean)=if (dark) 0xff101316.toInt() else 0xfff6f8fa.toInt()
    fun surface(dark:Boolean)=if (dark) 0xff1c2329.toInt() else 0xffffffff.toInt()
    fun text(dark:Boolean)=if (dark) 0xfff5f7fa.toInt() else 0xff15202a.toInt()
    fun detail(dark:Boolean)=if (dark) 0xffacb5bf.toInt() else 0xff586675.toInt()
    fun accent(dark:Boolean)=if (dark) 0xff63e5b5.toInt() else 0xff007c5a.toInt()
    fun bannerTitle(dark:Boolean)=if (dark) text(true) else 0xff103e40.toInt()
    fun bannerDetail(dark:Boolean)=if (dark) 0xffc4e9eb.toInt() else 0xff315f62.toInt()
}
