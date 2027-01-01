package io.github.whitemoon319.yinli.glass

import io.github.whitemoon319.yinli.GestureNavigation
import io.github.whitemoon319.yinli.Yinli
import io.github.whitemoon319.yinli.AdaptivePlayer
import io.github.whitemoon319.yinli.GlassStyle
import io.github.whitemoon319.yinli.glassStyle
import io.github.whitemoon319.yinli.glassColor
import io.github.whitemoon319.yinli.enabled

import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.RelativeLayout
import io.github.whitemoon319.yinli.GlassLog
import kotlin.math.roundToInt

/** Match the controller's own view subtree. Never look for a song title or a button elsewhere. */
internal class NativeBottom private constructor(
    val nav: ViewGroup,
    private val clip: ViewGroup,
    val frame: ViewGroup,
    val host: ViewGroup,
    val page: View,
    private val skin: View,
    val detail:Boolean=false,
) {
    companion object {
        private fun ViewGroup.child(name: String): View? {
            for (i in 0 until childCount) {
                val child = getChildAt(i)
                if (child.javaClass.simpleName == name) return child
            }
            return null
        }

        private fun skin(clip:ViewGroup)=(0 until clip.childCount).asSequence().map { clip.getChildAt(it) }
            .singleOrNull { it is ViewGroup && it.child("ClipTopFrameLayout")!=null }

        fun find(nav: ViewGroup): NativeBottom? {
            val clip = nav.parent as? ViewGroup ?: return null
            if (clip.javaClass.simpleName != "ClipBottomConstraintLayout") return null
            val frame = clip.parent as? FrameLayout ?: return null
            val host = frame.parent as? FrameLayout ?: return null
            val page = host.child("StackLayout") ?: return null
            return NativeBottom(nav,clip,frame,host,page,skin(clip) ?: return null)
        }

        fun findDetail(content:ViewGroup):NativeBottom? {
            // FragmentActivityWithMinibar inflates the same clip directly into a RelativeLayout.
            // Require the page and native controls to be siblings, with the controls on top.
            fun locate(v:ViewGroup,depth:Int):RelativeLayout? {
                if (v is RelativeLayout && v.javaClass.simpleName=="TouchEventAwareRelativeLayout") return v
                if (depth<=0) return null
                for (i in 0 until v.childCount) {
                    val child=v.getChildAt(i) as? ViewGroup ?: continue
                    if (child.visibility!=View.GONE) locate(child,depth-1)?.let { return it }
                }
                return null
            }
            val host=locate(content,3) ?: return null
            val page=host.child("StackLayout") ?: return null
            val clip=host.child("ClipBottomConstraintLayout") as? ViewGroup ?: return null
            if (host.indexOfChild(page)>=host.indexOfChild(clip)) return null
            if ((0 until clip.childCount).none { (clip.getChildAt(it) as? FrameLayout)?.child("MinibarRootLayout")!=null }) return null
            // The clip itself is the attachment anchor. Empty or absent tabs are normal here.
            return NativeBottom(clip,clip,clip,host,page,skin(clip) ?: return null,true)
        }
    }

    private val d = nav.resources.displayMetrics.density
    private val desktop = DesktopInsets(page, nav)
    private val glass = !detail && Yinli.enabled("glass")
    private val custom = if (Yinli.config.glassStyle() == GlassStyle.LIQUID) Yinli.config.glassColor() else null
    private val playerGlass = Yinli.enabled("playerGlass")
    private var hostDark:Boolean? = null
    private var nextSkinCheck=0L
    private val originalX = nav.translationX
    private val originalY = frame.translationY
    private val originalAccess = nav.importantForAccessibility
    private val skinClip = skin.clipBounds
    private val empty = Rect()
    private val bounds = Rect()
    private var player: Player? = null
    private var lastProbe = -1L
    private var changed = false
    private var nextAudit = 0L
    private var lastRootHeight = -1
    private var lastClipY = Float.NaN
    private var lastBoxY = Float.NaN
    private var lastBottom = -1
    private var movedTop=Int.MIN_VALUE
    private var movedBy=0
    // The detail clip animates its own translationY. Offset its layout position without
    // cancelling that animation or moving the hit region outside a clipping parent.
    private fun detailOffset():Int = if (detail && clip.top==movedTop) movedBy else 0
    private fun moveDetail(amount:Int) {
        val delta=amount-detailOffset()
        if (delta!=0) clip.offsetTopAndBottom(delta)
        movedBy=amount;movedTop=clip.top
    }
    private val hiddenViews = ArrayList<View>()
    private val savedBackgrounds = HashMap<View, Drawable?>()
    private var surfaceHidden = false
    private var savedSkinVisibility = skin.visibility
    private var savedSkinAlpha = skin.alpha

    private fun hideBackground(view: View) {
        if (!hiddenViews.contains(view)) {
            hiddenViews.add(view)
            savedBackgrounds[view] = view.background
        } else if (view.background != null) {
            // The host can apply a new skin while we are active; remember its latest plate.
            savedBackgrounds[view] = view.background
        }
        if (view.background != null) view.background = null
    }

    private fun hideOriginalSurface() {
        if (!surfaceHidden) {
            surfaceHidden = true
            savedSkinVisibility = skin.visibility
            savedSkinAlpha = skin.alpha
        }
        // Hide QQ Music's original rounded bottom plate and skin behind the glass.
        if (skin.visibility != View.INVISIBLE) skin.visibility = View.INVISIBLE
        if (skin.alpha != 0f) skin.alpha = 0f
        hideBackground(clip)
        hideBackground(frame)
        if (glass) hideBackground(nav)
        hideBackground(skin)
        if (playerGlass) player?.background?.let { hideBackground(it) }
    }

    private fun restoreOriginalSurface() {
        if (!surfaceHidden) return
        if (skin.visibility == View.INVISIBLE) skin.visibility = savedSkinVisibility
        if (skin.alpha == 0f) skin.alpha = savedSkinAlpha
        for (i in hiddenViews.indices.reversed()) {
            val view = hiddenViews[i]
            if (view.background == null) view.background = savedBackgrounds[view]
        }
        hiddenViews.clear()
        savedBackgrounds.clear()
        surfaceHidden = false
    }

    private class Player(val box: FrameLayout, val root: ViewGroup, val background: View?) {
        val corners = ArtworkCorners(root)
        val alignment=MinibarAlignment(root)
        val sx = root.scaleX
        val sy = root.scaleY
        val x = root.translationX
        val y = root.translationY
        val originalClip = background?.clipBounds
        var changed = false
        private val colours=MinibarInk()
        private var nextTint=0L
        fun contrast(now:Long,layout:Boolean,rgb:Int?) {
            if (rgb==null) { colours.restore();return }
            if (!layout && now<nextTint) return
            nextTint=now+500
            colours.apply(root,rgb)
        }

        fun restore() {
            if (!changed) return
            changed = false
            colours.restore()
            corners.restore()
            alignment.restore()
            root.scaleX = sx
            root.scaleY = sy
            root.translationX = x
            root.translationY = y
            background?.clipBounds = originalClip
        }
    }

    private fun findPlayer(): Player? {
        for (i in 0 until clip.childCount) {
            val box = clip.getChildAt(i) as? FrameLayout ?: continue
            val root = box.child("MinibarRootLayout") as? ViewGroup ?: continue
            val background = (0 until box.childCount).map { box.getChildAt(it) }.firstOrNull {
                it !== root && it is ViewGroup && it.child("MiniBarContentChangeImageView") != null
            }
            GlassLog.i("native player bound, background=${background != null}")
            return Player(box, root, background)
        }
        return null
    }

    private fun mask(view: View) {
        if (!view.getClipBounds(bounds) || !bounds.isEmpty) view.clipBounds = empty
    }

    /** Keep QQ Music's visibility, alpha and animation state intact. Only the controls stay on top. */
    fun update(main: Boolean, now: Long, layoutChanged: Boolean, previous: Bars, gateBottom:Int): Bars {
        if (!nav.isAttachedToWindow || !frame.isShown ||
            !clip.isShown || clip.alpha <= 0.01f || frame.alpha <= 0.01f || host.height <= 0) {
            return if (previous.nav || previous.player) Bars(false, false) else previous
        }
        if (!changed) {
            changed = true
            if (glass) nav.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        }
        // QQ re-applies visibility and alpha after a tab switch. Moving only the native row
        // out of the parent also removes its invisible tap targets without changing selection.
        val offscreen = host.width.toFloat() + nav.width
        if (glass && nav.translationX != offscreen) nav.translationX = offscreen
        val showNav = !detail && main && nav.isShown && nav.width>0 && nav.height>0 && nav.alpha>.01f && clip.translationY < nav.height * 0.5f &&
            frame.top + clip.y + nav.top < host.height
        if (player?.root?.isAttachedToWindow == false) {
            player?.restore()
            player = null
            lastProbe = -1
        }
        if (player == null && (lastProbe < 0 || now - lastProbe >= 500L)) {
            lastProbe = now
            player = findPlayer()
        }
        if (main && layoutChanged) desktop.apply(now)
        val p = player
        val clipTop=if (detail) clip.y-detailOffset() else frame.top+clip.y
        val bottom=if (gateBottom in 1..host.height) gateBottom else host.height-host.paddingBottom-GestureNavigation.overlap(host)
        val showPlayer = p != null && p.root.isShown && p.root.width > 0 && p.root.height > 0 &&
            p.root.alpha > 0.1f && p.box.alpha > 0.1f && p.box.translationY < p.box.height * 0.5f &&
            clipTop + p.box.y + p.root.top < host.height
        // Most frames only move lyrics, the playback ring or the tab indicator.
        // Revisit transforms on layout / transition, and occasionally for host skin changes.
        if (!layoutChanged && now < nextAudit && previous.nav == showNav && previous.player == showPlayer &&
            lastClipY == clipTop && lastBottom==bottom && lastBoxY==(p?.box?.y ?: 0f) && lastRootHeight == (p?.root?.height ?: 0) &&
            (!surfaceHidden || (skin.visibility == View.INVISIBLE && skin.alpha == 0f))) return previous
        lastClipY = clipTop;lastBottom=bottom;lastBoxY=p?.box?.y ?: 0f
        lastRootHeight = p?.root?.height ?: 0
        nextAudit = now + 350L
        // Sample before hiding QQ's background. The offscreen native tabs still receive skin changes.
        if ((showNav || showPlayer) && (now>=nextSkinCheck || !surfaceHidden || nav.background!=null && glass)) {
            val entries=if (detail) emptyList() else HostNavigation.read(nav)
            val detected=HostNavigation.dark(entries,nav.background ?: savedBackgrounds[nav])
            if (detected!=null || entries.isNotEmpty()) hostDark=detected
            nextSkinCheck=now+500L
        }
        if (showNav || showPlayer) {
            hideOriginalSurface()
            mask(skin)
        } else {
            restoreOriginalSurface()
            if (skin.getClipBounds(bounds) && bounds.isEmpty) skin.clipBounds = skinClip
        }
        var expandedPx = 0
        var extraInset = 0
        if (showPlayer && playerGlass) {
            p.changed = true
            p.contrast(now,layoutChanged || previous.hostDark!=hostDark,custom ?: HostNavigation.surface(hostDark))
            p.background?.let(::mask)
            // The 54dp square artwork starts at the top left of the 68dp native touch area.
            // Scale the actual root, so MotionEvent coordinates follow the artwork and buttons.
            extraInset = AdaptivePlayer.inset(host.width, p.root.width, d, BarSize.side.value * d)
            val inset = (BarSize.side.value + 8f) * d + extraInset
            val scale = ((host.width - 2f * inset + 10f * d) / p.root.width).coerceIn(0.72f, 1f)
            if (p.root.scaleX != scale) p.root.scaleX = scale
            if (p.root.scaleY != scale) p.root.scaleY = scale
            val dx = inset - ((if (detail) 0 else frame.left) + clip.left + p.box.left + p.root.left) - p.root.pivotX * (1f - scale)
            if (p.root.translationX != dx) p.root.translationX = dx
            // QQ replaces the compact scene on long press and resizes MinibarRootLayout.
            // Anchor the control row to the bottom, growing only the top of the pane.
            val extra = (p.root.height - 68f * d).coerceAtLeast(0f)
            expandedPx = (extra * scale).roundToInt()
            if (expandedPx == 0) p.corners.apply(scale) else p.corners.restore()
            val center=bottom-(BarSize.playerBottom(showNav).value+BarSize.playerHeight.value/2f)*d
            val measured=if (!showNav && expandedPx==0) p.alignment.centre(layoutChanged || previous.nav)
                else { p.alignment.restore();null }
            val anchor=measured ?: (minOf(27f*d,p.root.height/2f)+extra)
            val artCenter=p.root.pivotY*(1f-scale)+anchor*scale
            val nativeCenter=clipTop+p.box.y+p.root.top+artCenter
            val dy=if (showNav) (center-nativeCenter).coerceIn(-28f*d,8f*d)
                else (center-nativeCenter).coerceIn(-80f*d,80f*d)
            if (detail) moveDetail(dy.roundToInt())
            else if (glass) {
                if (frame.translationY!=dy) frame.translationY=dy
            } else if (p.root.translationY!=dy) p.root.translationY=dy
        } else {
            p?.restore()
            if (detail) moveDetail(0) else if (frame.translationY!=originalY) frame.translationY=originalY
        }
        if (previous.nav == showNav && previous.player == showPlayer && previous.expandedPx == expandedPx && previous.hostDark == hostDark && previous.extraInsetPx == extraInset) return previous
        return Bars(showNav, showPlayer, expandedPx, hostDark, extraInset)
    }

    fun restore() {
        desktop.restore()
        player?.restore()
        restoreOriginalSurface()
        if (!changed) return
        changed = false
        if (detail) moveDetail(0) else {
            frame.translationY = originalY
            nav.translationX = originalX
            nav.importantForAccessibility = originalAccess
        }
        skin.clipBounds = skinClip
    }
}
