package io.github.whitemoon319.yinli

import android.app.Activity
import android.app.Dialog
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.Window
import android.view.WindowInsets
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** A window belonging to the player, using the same palette as the cover. */
internal class PlayerSheet(private val host:Activity, title:String, labels:List<String>, private val choose:(Int)->Unit) : Dialog(host,android.R.style.Theme_DeviceDefault_NoActionBar) {
    private val root = FrameLayout(host)
    private val panel = LinearLayout(host).apply { orientation=LinearLayout.VERTICAL }
    private val accent = if (Yinli.enabled("dynamic")) Yinli.track.accent else YinliUi.accent(true)
    private val base = mix(YinliUi.page(true),accent,.115f)
    private fun dp(n:Int) = root.dp(n)
    private fun text(s:String, size:Int, fg:Int, weight:Int)=TextView(host).apply {
        text=s; textSize=size.toFloat();setTextColor(fg);typeface=Typeface.create(Typeface.DEFAULT,weight,false)
        gravity=Gravity.CENTER_VERTICAL;maxLines=2;ellipsize=TextUtils.TruncateAt.END;includeFontPadding=false
    }
    private fun background(fill:Int,r:Int) = GradientDrawable().apply { setColor(fill);cornerRadius=dp(r).toFloat() }
    init {
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        setCancelable(true);setCanceledOnTouchOutside(true)
        val w=requireNotNull(window)
        w.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT));w.setDimAmount(YinliUi.dialogDim)
        w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        w.setGravity(Gravity.BOTTOM);w.setWindowAnimations(0)
        w.setDecorFitsSystemWindows(false)
        @Suppress("DEPRECATION")
        w.statusBarColor=Color.TRANSPARENT
        w.isStatusBarContrastEnforced=false
        @Suppress("DEPRECATION")
        w.navigationBarColor=Color.TRANSPARENT
        w.isNavigationBarContrastEnforced=false
        root.setOnClickListener { dismiss() }
        panel.isClickable=true
        panel.setPadding(dp(10),dp(9),dp(10),dp(12))
        panel.background=GradientDrawable(GradientDrawable.Orientation.TL_BR,intArrayOf(mix(base,Color.WHITE,.09f),base)).apply {
            cornerRadius=dp(YinliUi.playerRadius).toFloat();setStroke(maxOf(1,dp(1)/2),0x38ffffff)
        }
        panel.addView(View(host).apply { background=background(0x60ffffff,3) },LinearLayout.LayoutParams(dp(34),dp(4)).apply { gravity=Gravity.CENTER_HORIZONTAL;bottomMargin=dp(4) })
        panel.addView(text(title,14,0xbfffffff.toInt(),550).apply {setPadding(dp(16),dp(15),dp(16),dp(13))},-1,-2)
        val items=LinearLayout(host).apply {orientation=LinearLayout.VERTICAL}
        for ((i,s) in labels.withIndex()) {
            if (i!=0) items.addView(View(host).apply { setBackgroundColor(0x14ffffff) },LinearLayout.LayoutParams(-1,1).apply {leftMargin=dp(15);rightMargin=dp(15)})
            items.addView(text(s,16,YinliUi.text(true),550).apply {
                setPadding(dp(16),dp(8),dp(16),dp(8));minHeight=dp(55)
                background=RippleDrawable(ColorStateList.valueOf(0x29ffffff),null,background(Color.WHITE,YinliUi.tileRadius))
                setOnClickListener { dismiss(); if (!host.isDestroyed && !host.isFinishing) choose(i) }
            },-1,-2)
        }
        val height=minOf(labels.size*dp(56), (root.resources.displayMetrics.heightPixels*.43f).toInt())
        // Give up list height before clipping the cancel button on a short landscape window.
        panel.addView(ScrollView(host).apply { isVerticalScrollBarEnabled=false;addView(items,-1,-2) },
            LinearLayout.LayoutParams(-1,height,1f))
        panel.addView(text("取消",16,Color.WHITE,600).apply {
            gravity=Gravity.CENTER
            background=RippleDrawable(ColorStateList.valueOf(0x29ffffff),background(0x19ffffff,19),null)
            setOnClickListener { dismiss() }
        },LinearLayout.LayoutParams(-1,dp(49)).apply { topMargin=dp(8) })
        root.addView(panel,FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL))
        root.setPadding(dp(12),dp(16),dp(12),dp(22))
        root.setOnApplyWindowInsetsListener { _,insets ->
            val pad=insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            root.setPadding(dp(12)+pad.left,dp(8)+pad.top,dp(12)+pad.right,dp(8)+pad.bottom);insets
        }
        setContentView(root)
    }
    override fun onStart() {
        super.onStart();window?.setLayout(WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.MATCH_PARENT)
        panel.translationY=dp(42).toFloat();panel.alpha=0f
        panel.animate().translationY(0f).alpha(1f).setInterpolator(DecelerateInterpolator(1.7f)).setDuration(220).start()
    }
}
